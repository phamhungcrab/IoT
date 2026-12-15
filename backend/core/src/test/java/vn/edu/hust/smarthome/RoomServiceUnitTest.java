package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.DuplicateResourceException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.room.CreateRoomRequest;
import vn.edu.hust.smarthome.dto.room.PatchRoomRequest;
import vn.edu.hust.smarthome.dto.room.RoomResponse;
import vn.edu.hust.smarthome.dto.room.UpdateRoomRequest;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.RoomEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RoomRepository;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.RoomService;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoomServiceUnitTest {

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private HomeRepository homeRepository;

    @Mock
    private DeviceRepository deviceRepository;

    private RoomService roomService;
    private UserPrincipal homeAdminPrincipal;
    private HomeEntity home1;
    private RoomEntity room1;
    private RoomEntity room2;

    @BeforeEach
    void setUp() {
        roomService = new RoomService(roomRepository, homeRepository, deviceRepository);

        UserEntity adminUser = UserEntity.builder()
                .id(2L)
                .username("owner")
                .email("owner@smarthome.local")
                .passwordHash("hash")
                .fullName("Owner")
                .systemRole(SystemRole.ROLE_USER)
                .isActive(true)
                .build();
        homeAdminPrincipal = new UserPrincipal(adminUser);

        home1 = HomeEntity.builder().id(1L).name("Nhà 1").owner(adminUser).build();
        Instant now = Instant.parse("2026-12-15T06:00:00Z");
        room1 = RoomEntity.builder()
                .id(10L)
                .home(home1)
                .name("Phòng Khách")
                .description("Khu vực Node A")
                .createdAt(now)
                .updatedAt(now)
                .build();
        room2 = RoomEntity.builder()
                .id(11L)
                .home(home1)
                .name("Phòng Ngủ")
                .description(null)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    @Test
    void listRooms_ReturnsPagedRoomsWithBatchDeviceCounts() {
        Pageable pageable = PageRequest.of(0, 20);
        when(homeRepository.existsById(1L)).thenReturn(true);
        when(roomRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(room1, room2), pageable, 2));
        when(deviceRepository.countByRoomIdIn(List.of(10L, 11L)))
                .thenReturn(List.<Object[]>of(new Object[]{10L, 2L}));

        PageResponse<RoomResponse> result = roomService.listRooms(homeAdminPrincipal, 1L, "phòng", pageable);

        assertEquals(2, result.getItems().size());
        assertEquals(2L, result.getTotalElements());
        assertEquals(10L, result.getItems().get(0).getId());
        assertEquals(2L, result.getItems().get(0).getDeviceCount());
        assertEquals(11L, result.getItems().get(1).getId());
        assertEquals(0L, result.getItems().get(1).getDeviceCount());
    }

    @Test
    void listRooms_WhenEmptyOrHomeMissing_HandlesCorrectly() {
        Pageable pageable = PageRequest.of(0, 20);
        when(homeRepository.existsById(1L)).thenReturn(true);
        when(roomRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        PageResponse<RoomResponse> empty = roomService.listRooms(homeAdminPrincipal, 1L, null, pageable);
        assertTrue(empty.getItems().isEmpty());
        verify(deviceRepository, never()).countByRoomIdIn(any());

        when(homeRepository.existsById(999L)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class,
                () -> roomService.listRooms(homeAdminPrincipal, 999L, null, pageable));
    }

    @Test
    void getRoom_ReturnsRoomWithDeviceCount_OrThrowsNotFound() {
        when(homeRepository.existsById(1L)).thenReturn(true);
        when(roomRepository.findByIdAndHomeId(10L, 1L)).thenReturn(Optional.of(room1));
        when(deviceRepository.countByRoomId(10L)).thenReturn(3L);

        RoomResponse response = roomService.getRoom(homeAdminPrincipal, 1L, 10L);
        assertEquals(10L, response.getId());
        assertEquals(1L, response.getHomeId());
        assertEquals("Phòng Khách", response.getName());
        assertEquals(3L, response.getDeviceCount());

        when(roomRepository.findByIdAndHomeId(99L, 1L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> roomService.getRoom(homeAdminPrincipal, 1L, 99L));
    }

    @Test
    void createRoom_TrimsFields_AndRejectsDuplicateNameIgnoreCase() {
        when(homeRepository.findById(1L)).thenReturn(Optional.of(home1));
        when(roomRepository.existsByHomeIdAndNameIgnoreCase(1L, "Phòng Bếp")).thenReturn(false);
        when(roomRepository.saveAndFlush(any(RoomEntity.class))).thenAnswer(inv -> {
            RoomEntity e = inv.getArgument(0);
            e.setId(15L);
            e.setCreatedAt(Instant.now());
            e.setUpdatedAt(Instant.now());
            return e;
        });

        RoomResponse created = roomService.createRoom(
                homeAdminPrincipal,
                1L,
                CreateRoomRequest.builder().name("  Phòng Bếp  ").description("   ").build()
        );

        ArgumentCaptor<RoomEntity> captor = ArgumentCaptor.forClass(RoomEntity.class);
        verify(roomRepository).saveAndFlush(captor.capture());
        assertEquals("Phòng Bếp", captor.getValue().getName());
        assertNull(captor.getValue().getDescription());
        assertEquals(0L, created.getDeviceCount());

        when(roomRepository.existsByHomeIdAndNameIgnoreCase(1L, "Phòng Khách")).thenReturn(true);
        DuplicateResourceException dupEx = assertThrows(
                DuplicateResourceException.class,
                () -> roomService.createRoom(homeAdminPrincipal, 1L,
                        CreateRoomRequest.builder().name("Phòng Khách").build())
        );
        assertEquals("room.error.name_exists", dupEx.getMessage());
    }

    @Test
    void updateRoom_UpdatesFields_AllowsOwnCaseChange_AndRejectsConflict() {
        when(homeRepository.existsById(1L)).thenReturn(true);
        when(roomRepository.findByIdAndHomeId(10L, 1L)).thenReturn(Optional.of(room1));
        when(roomRepository.existsByHomeIdAndNameIgnoreCaseAndIdNot(1L, "PHÒNG KHÁCH", 10L)).thenReturn(false);
        when(roomRepository.saveAndFlush(any(RoomEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(deviceRepository.countByRoomId(10L)).thenReturn(1L);

        RoomResponse updated = roomService.updateRoom(
                homeAdminPrincipal,
                1L,
                10L,
                UpdateRoomRequest.builder().name(" PHÒNG KHÁCH ").description("").build()
        );
        assertEquals("PHÒNG KHÁCH", updated.getName());
        assertNull(updated.getDescription());
        assertEquals(1L, updated.getDeviceCount());

        when(roomRepository.existsByHomeIdAndNameIgnoreCaseAndIdNot(1L, "Phòng Ngủ", 10L)).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> roomService.updateRoom(
                homeAdminPrincipal,
                1L,
                10L,
                UpdateRoomRequest.builder().name("Phòng Ngủ").description("Desc").build()
        ));
    }

    @Test
    void patchRoom_HandlesPartialUpdates_ClearDescription_AndBlankNameValidation() {
        when(homeRepository.existsById(1L)).thenReturn(true);
        when(roomRepository.findByIdAndHomeId(10L, 1L)).thenReturn(Optional.of(room1));
        when(roomRepository.saveAndFlush(any(RoomEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(deviceRepository.countByRoomId(10L)).thenReturn(1L);

        RoomResponse cleared = roomService.patchRoom(
                homeAdminPrincipal,
                1L,
                10L,
                PatchRoomRequest.builder().clearDescription(true).description("Ignored").build()
        );
        assertEquals("Phòng Khách", cleared.getName());
        assertNull(cleared.getDescription());

        BadRequestException blankEx = assertThrows(
                BadRequestException.class,
                () -> roomService.patchRoom(homeAdminPrincipal, 1L, 10L,
                        PatchRoomRequest.builder().name("   ").build())
        );
        assertEquals("room.error.name_blank", blankEx.getMessage());
    }

    @Test
    void deleteRoom_ClearsAssignedDevicesBeforeDeletingRoom() {
        when(homeRepository.existsById(1L)).thenReturn(true);
        when(roomRepository.findByIdAndHomeId(10L, 1L)).thenReturn(Optional.of(room1));
        when(deviceRepository.clearRoomByRoomId(10L)).thenReturn(2);

        roomService.deleteRoom(homeAdminPrincipal, 1L, 10L);

        InOrder inOrder = inOrder(deviceRepository, roomRepository);
        inOrder.verify(deviceRepository).clearRoomByRoomId(10L);
        inOrder.verify(roomRepository).deleteById(10L);
        inOrder.verify(roomRepository).flush();
    }
}
