package vn.edu.hust.smarthome.service.room;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RoomRepository;
import vn.edu.hust.smarthome.security.UserPrincipal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class RoomService {

    private final RoomRepository roomRepository;
    private final HomeRepository homeRepository;
    private final DeviceRepository deviceRepository;

    @Transactional(readOnly = true)
    public PageResponse<RoomResponse> listRooms(
            UserPrincipal currentUser,
            Long homeId,
            String keyword,
            Pageable pageable
    ) {
        ensureHomeExists(homeId);

        Specification<RoomEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("home").get("id"), homeId));

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<RoomEntity> page = roomRepository.findAll(spec, pageable);
        if (page.isEmpty()) {
            return PageResponse.empty(pageable.getPageNumber(), pageable.getPageSize());
        }

        List<Long> roomIds = page.getContent().stream().map(RoomEntity::getId).toList();
        Map<Long, Long> deviceCounts = new HashMap<>();
        if (!roomIds.isEmpty()) {
            for (Object[] row : deviceRepository.countByRoomIdIn(roomIds)) {
                if (row[0] != null && row[1] != null) {
                    deviceCounts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
                }
            }
        }

        List<RoomResponse> items = page.getContent().stream()
                .map(room -> toResponse(room, deviceCounts.getOrDefault(room.getId(), 0L)))
                .toList();

        return PageResponse.of(items, page);
    }

    @Transactional(readOnly = true)
    public RoomResponse getRoom(UserPrincipal currentUser, Long homeId, Long roomId) {
        ensureHomeExists(homeId);
        RoomEntity room = findRoomInHomeOrThrow(homeId, roomId);
        long deviceCount = deviceRepository.countByRoomId(room.getId());
        return toResponse(room, deviceCount);
    }

    @Transactional
    public RoomResponse createRoom(UserPrincipal currentUser, Long homeId, CreateRoomRequest request) {
        HomeEntity home = homeRepository.findById(homeId)
                .orElseThrow(() -> new ResourceNotFoundException("Home", "id", homeId));

        String trimmedName = request.getName().trim();
        if (roomRepository.existsByHomeIdAndNameIgnoreCase(homeId, trimmedName)) {
            throw new DuplicateResourceException("room.error.name_exists", trimmedName);
        }

        RoomEntity saved = roomRepository.saveAndFlush(RoomEntity.builder()
                .home(home)
                .name(trimmedName)
                .description(trimToNull(request.getDescription()))
                .build());

        return toResponse(saved, 0L);
    }

    @Transactional
    public RoomResponse updateRoom(
            UserPrincipal currentUser,
            Long homeId,
            Long roomId,
            UpdateRoomRequest request
    ) {
        ensureHomeExists(homeId);
        RoomEntity room = findRoomInHomeOrThrow(homeId, roomId);

        String trimmedName = request.getName().trim();
        if (roomRepository.existsByHomeIdAndNameIgnoreCaseAndIdNot(homeId, trimmedName, roomId)) {
            throw new DuplicateResourceException("room.error.name_exists", trimmedName);
        }

        room.setName(trimmedName);
        room.setDescription(trimToNull(request.getDescription()));

        RoomEntity updated = roomRepository.saveAndFlush(room);
        long deviceCount = deviceRepository.countByRoomId(updated.getId());
        return toResponse(updated, deviceCount);
    }

    @Transactional
    public RoomResponse patchRoom(
            UserPrincipal currentUser,
            Long homeId,
            Long roomId,
            PatchRoomRequest request
    ) {
        ensureHomeExists(homeId);
        RoomEntity room = findRoomInHomeOrThrow(homeId, roomId);

        if (request.getName() != null) {
            if (request.getName().isBlank()) {
                throw new BadRequestException("room.error.name_blank");
            }
            String trimmedName = request.getName().trim();
            if (roomRepository.existsByHomeIdAndNameIgnoreCaseAndIdNot(homeId, trimmedName, roomId)) {
                throw new DuplicateResourceException("room.error.name_exists", trimmedName);
            }
            room.setName(trimmedName);
        }

        if (Boolean.TRUE.equals(request.getClearDescription())) {
            room.setDescription(null);
        } else if (request.getDescription() != null) {
            room.setDescription(trimToNull(request.getDescription()));
        }

        RoomEntity updated = roomRepository.saveAndFlush(room);
        long deviceCount = deviceRepository.countByRoomId(updated.getId());
        return toResponse(updated, deviceCount);
    }

    @Transactional
    public void deleteRoom(UserPrincipal currentUser, Long homeId, Long roomId) {
        ensureHomeExists(homeId);
        RoomEntity room = findRoomInHomeOrThrow(homeId, roomId);

        deviceRepository.clearRoomByRoomId(room.getId());
        roomRepository.deleteById(room.getId());
        roomRepository.flush();
    }

    private void ensureHomeExists(Long homeId) {
        if (!homeRepository.existsById(homeId)) {
            throw new ResourceNotFoundException("Home", "id", homeId);
        }
    }

    private RoomEntity findRoomInHomeOrThrow(Long homeId, Long roomId) {
        return roomRepository.findByIdAndHomeId(roomId, homeId)
                .orElseThrow(() -> new ResourceNotFoundException("Room", "id", roomId));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private RoomResponse toResponse(RoomEntity room, long deviceCount) {
        return RoomResponse.builder()
                .id(room.getId())
                .homeId(room.getHome().getId())
                .name(room.getName())
                .description(room.getDescription())
                .deviceCount(deviceCount)
                .createdAt(room.getCreatedAt())
                .updatedAt(room.getUpdatedAt())
                .build();
    }
}
