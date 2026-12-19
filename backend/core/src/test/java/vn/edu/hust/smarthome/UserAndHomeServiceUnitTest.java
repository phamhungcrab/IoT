package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.DuplicateResourceException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.dto.auth.UserProfileResponse;
import vn.edu.hust.smarthome.dto.home.AddHomeMemberRequest;
import vn.edu.hust.smarthome.dto.home.CreateHomeRequest;
import vn.edu.hust.smarthome.dto.home.CreateJoinRequest;
import vn.edu.hust.smarthome.dto.home.CreateJoinRequestByCodeRequest;
import vn.edu.hust.smarthome.dto.home.HomeJoinRequestResponse;
import vn.edu.hust.smarthome.dto.home.HomeMemberResponse;
import vn.edu.hust.smarthome.dto.home.HomeResponse;
import vn.edu.hust.smarthome.dto.home.ReviewJoinRequest;
import vn.edu.hust.smarthome.dto.home.UpdateHomeMemberRoleRequest;
import vn.edu.hust.smarthome.dto.user.AdminUpdateUserRequest;
import vn.edu.hust.smarthome.dto.user.CreateUserRequest;
import vn.edu.hust.smarthome.dto.user.UserSummaryResponse;
import vn.edu.hust.smarthome.entity.AutomationConfigEntity;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.HomeJoinRequestEntity;
import vn.edu.hust.smarthome.entity.HomeMemberEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.entity.enums.JoinRequestStatus;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.AutomationConfigRepository;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeJoinRequestRepository;
import vn.edu.hust.smarthome.repository.HomeMemberRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RefreshTokenRepository;
import vn.edu.hust.smarthome.repository.RoomRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.HomePermissionService;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.DeviceService;
import vn.edu.hust.smarthome.service.HomeService;
import vn.edu.hust.smarthome.service.ThingsboardGateway;
import vn.edu.hust.smarthome.service.DeviceMetaCacheService;
import vn.edu.hust.smarthome.service.UserService;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserAndHomeServiceUnitTest {

    @Mock
    private HomeRepository homeRepository;
    @Mock
    private HomeMemberRepository homeMemberRepository;
    @Mock
    private HomeJoinRequestRepository homeJoinRequestRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RoomRepository roomRepository;
    @Mock
    private DeviceRepository deviceRepository;
    @Mock
    private DeviceLatestStateRepository deviceLatestStateRepository;
    @Mock
    private AutomationConfigRepository automationConfigRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private ThingsboardGateway thingsboardGateway;
    @Mock
    private DeviceMetaCacheService deviceMetaCacheService;

    private HomePermissionService homePermissionService;
    private HomeService homeService;
    private UserService userService;
    private DeviceService deviceService;

    private UserEntity sysAdminEntity;
    private UserEntity homeAdminEntity;
    private UserEntity memberEntity;
    private UserEntity outsiderEntity;

    private UserPrincipal sysAdminPrincipal;
    private UserPrincipal homeAdminPrincipal;
    private UserPrincipal memberPrincipal;
    private UserPrincipal outsiderPrincipal;

    private HomeEntity sampleHome;

    @BeforeEach
    void setUp() {
        homePermissionService = new HomePermissionService(homeRepository, homeMemberRepository, deviceRepository);
        homeService = new HomeService(
                homeRepository,
                homeMemberRepository,
                homeJoinRequestRepository,
                userRepository,
                roomRepository,
                deviceRepository,
                automationConfigRepository,
                homePermissionService
        );
        userService = new UserService(
                userRepository,
                homeRepository,
                homeMemberRepository,
                refreshTokenRepository,
                passwordEncoder
        );
        deviceService = new DeviceService(
                deviceRepository,
                deviceLatestStateRepository,
                roomRepository,
                homePermissionService,
                thingsboardGateway,
                deviceMetaCacheService
        );

        sysAdminEntity = UserEntity.builder()
                .id(1L).username("admin").email("admin@smarthome.local")
                .passwordHash("hash").fullName("Sys Admin")
                .systemRole(SystemRole.ROLE_ADMIN).isActive(true)
                .createdAt(Instant.now()).updatedAt(Instant.now()).build();

        homeAdminEntity = UserEntity.builder()
                .id(2L).username("homeadmin").email("homeadmin@smarthome.local")
                .passwordHash("hash").fullName("Home Admin")
                .systemRole(SystemRole.ROLE_USER).isActive(true)
                .createdAt(Instant.now()).updatedAt(Instant.now()).build();

        memberEntity = UserEntity.builder()
                .id(3L).username("member").email("member@smarthome.local")
                .passwordHash("hash").fullName("Member User")
                .systemRole(SystemRole.ROLE_USER).isActive(true)
                .createdAt(Instant.now()).updatedAt(Instant.now()).build();

        outsiderEntity = UserEntity.builder()
                .id(4L).username("outsider").email("outsider@smarthome.local")
                .passwordHash("hash").fullName("Outsider User")
                .systemRole(SystemRole.ROLE_USER).isActive(true)
                .createdAt(Instant.now()).updatedAt(Instant.now()).build();

        sysAdminPrincipal = new UserPrincipal(sysAdminEntity);
        homeAdminPrincipal = new UserPrincipal(homeAdminEntity);
        memberPrincipal = new UserPrincipal(memberEntity);
        outsiderPrincipal = new UserPrincipal(outsiderEntity);

        sampleHome = HomeEntity.builder()
                .id(10L).name("Smart Villa").address("Hanoi")
                .owner(homeAdminEntity).inviteCode("ABCD1234")
                .createdAt(Instant.now()).updatedAt(Instant.now()).build();
    }

    @Test
    void homePermissionService_ChecksHomeAndDeviceMembershipAndThrows404WhenMissing() {
        // Missing home throws 404
        when(homeRepository.existsById(999L)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> homePermissionService.canAccessHome(memberPrincipal, 999L));
        assertThrows(ResourceNotFoundException.class, () -> homePermissionService.canManageHome(homeAdminPrincipal, 999L));

        // Existing home checks membership and ADMIN role
        when(homeRepository.existsById(10L)).thenReturn(true);
        when(homeMemberRepository.existsByHomeIdAndUserId(10L, 3L)).thenReturn(true);
        when(homeMemberRepository.existsByHomeIdAndUserId(10L, 4L)).thenReturn(false);
        assertTrue(homePermissionService.canAccessHome(memberPrincipal, 10L));
        assertFalse(homePermissionService.canAccessHome(outsiderPrincipal, 10L));

        when(homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(10L, 2L, Set.of(HomeRole.ADMIN))).thenReturn(true);
        when(homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(10L, 3L, Set.of(HomeRole.ADMIN))).thenReturn(false);
        assertTrue(homePermissionService.canManageHome(homeAdminPrincipal, 10L));
        assertFalse(homePermissionService.canManageHome(memberPrincipal, 10L));

        // Missing device throws 404
        when(deviceRepository.findById("missing")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> homePermissionService.canAccessDevice(memberPrincipal, "missing"));
        assertThrows(ResourceNotFoundException.class, () -> homePermissionService.canManageDevice(homeAdminPrincipal, "missing"));

        // Existing device delegates to its home
        DeviceEntity device = DeviceEntity.builder().id("node-a").home(sampleHome).build();
        when(deviceRepository.findById("node-a")).thenReturn(Optional.of(device));
        assertTrue(homePermissionService.canAccessDevice(memberPrincipal, "node-a"));
        assertFalse(homePermissionService.canAccessDevice(outsiderPrincipal, "node-a"));
        assertTrue(homePermissionService.canManageDevice(homeAdminPrincipal, "node-a"));
        assertFalse(homePermissionService.canManageDevice(memberPrincipal, "node-a"));

        // DeviceService deleteDevice deletes cleanly once @PreAuthorize passed
        deviceService.deleteDevice(homeAdminPrincipal, "node-a");
        verify(deviceRepository).delete(device);
    }

    @Test
    void createHome_ValidatesResidentAdminAndCreatesAdminMembersAndConfig() {
        CreateHomeRequest req = CreateHomeRequest.builder()
                .name("Smart Home")
                .address("HUST")
                .adminUserId(2L)
                .memberUserIds(List.of(3L, 2L, 3L))
                .build();

        // Assigning ROLE_ADMIN as admin_user_id -> 400
        when(userRepository.findById(1L)).thenReturn(Optional.of(sysAdminEntity));
        CreateHomeRequest invalidAdminReq = CreateHomeRequest.builder()
                .name("Invalid")
                .adminUserId(1L)
                .build();
        assertThrows(BadRequestException.class, () -> homeService.createHome(sysAdminPrincipal, invalidAdminReq));

        // Assigning inactive user as admin_user_id -> 400
        UserEntity inactiveUser = UserEntity.builder()
                .id(9L).username("inactive").email("i@smarthome.local")
                .passwordHash("h").fullName("Inactive")
                .systemRole(SystemRole.ROLE_USER).isActive(false).build();
        when(userRepository.findById(9L)).thenReturn(Optional.of(inactiveUser));
        CreateHomeRequest inactiveAdminReq = CreateHomeRequest.builder()
                .name("Inactive")
                .adminUserId(9L)
                .build();
        assertThrows(BadRequestException.class, () -> homeService.createHome(sysAdminPrincipal, inactiveAdminReq));

        // Valid creation
        when(userRepository.findById(2L)).thenReturn(Optional.of(homeAdminEntity));
        when(userRepository.findById(3L)).thenReturn(Optional.of(memberEntity));
        when(homeRepository.existsByInviteCode(anyString())).thenReturn(false);
        when(homeRepository.saveAndFlush(any(HomeEntity.class))).thenAnswer(inv -> {
            HomeEntity h = inv.getArgument(0);
            h.setId(100L);
            h.setCreatedAt(Instant.now());
            h.setUpdatedAt(Instant.now());
            return h;
        });
        when(homeMemberRepository.countByHomeId(100L)).thenReturn(2L);
        when(roomRepository.countByHomeId(100L)).thenReturn(0L);
        when(deviceRepository.countByHomeId(100L)).thenReturn(0L);

        HomeResponse response = homeService.createHome(sysAdminPrincipal, req);

        assertEquals(100L, response.getId());
        assertEquals(2L, response.getPrimaryAdmin().getId());
        assertNotNull(response.getInviteCode());
        assertEquals(8, response.getInviteCode().length());
        assertEquals(2L, response.getMemberCount());

        ArgumentCaptor<HomeMemberEntity> memberCaptor = ArgumentCaptor.forClass(HomeMemberEntity.class);
        verify(homeMemberRepository, times(2)).save(memberCaptor.capture());
        List<HomeMemberEntity> savedMembers = memberCaptor.getAllValues();
        assertTrue(savedMembers.stream().anyMatch(m -> m.getUser().getId().equals(2L) && m.getHomeRole() == HomeRole.ADMIN));
        assertTrue(savedMembers.stream().anyMatch(m -> m.getUser().getId().equals(3L) && m.getHomeRole() == HomeRole.MEMBER));

        verify(automationConfigRepository).save(any(AutomationConfigEntity.class));
    }

    @Test
    void getHomeAndRegenerateInviteCode_RespectRoleVisibility() {
        when(homeRepository.findById(10L)).thenReturn(Optional.of(sampleHome));
        when(homeMemberRepository.countByHomeId(10L)).thenReturn(2L);
        when(roomRepository.countByHomeId(10L)).thenReturn(1L);
        when(deviceRepository.countByHomeId(10L)).thenReturn(2L);

        // MEMBER sees inviteCode = null
        HomeMemberEntity memberMembership = HomeMemberEntity.builder()
                .id(1L).home(sampleHome).user(memberEntity).homeRole(HomeRole.MEMBER).build();
        when(homeMemberRepository.findByHomeIdAndUserId(10L, 3L)).thenReturn(Optional.of(memberMembership));

        HomeResponse memberView = homeService.getHome(memberPrincipal, 10L);
        assertNull(memberView.getInviteCode());
        assertEquals(HomeRole.MEMBER, memberView.getMyHomeRole());

        // Home ADMIN sees inviteCode
        HomeMemberEntity adminMembership = HomeMemberEntity.builder()
                .id(2L).home(sampleHome).user(homeAdminEntity).homeRole(HomeRole.ADMIN).build();
        when(homeMemberRepository.findByHomeIdAndUserId(10L, 2L)).thenReturn(Optional.of(adminMembership));

        HomeResponse adminView = homeService.getHome(homeAdminPrincipal, 10L);
        assertEquals("ABCD1234", adminView.getInviteCode());
        assertEquals(HomeRole.ADMIN, adminView.getMyHomeRole());

        // Regenerate invite code updates code for ADMIN
        when(homeRepository.existsByInviteCode(anyString())).thenReturn(false);
        when(homeRepository.saveAndFlush(any(HomeEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        HomeResponse regenerated = homeService.regenerateInviteCode(homeAdminPrincipal, 10L);
        assertNotNull(regenerated.getInviteCode());
        assertNotEquals("ABCD1234", regenerated.getInviteCode());
    }

    @Test
    void addMemberAutoApprovesPending_AndLastAdminInvariantShiftsOwner() {
        when(homeRepository.findById(10L)).thenReturn(Optional.of(sampleHome));

        // Add outsider by username_or_email with pending join request
        when(userRepository.findByUsername("outsider")).thenReturn(Optional.of(outsiderEntity));
        when(userRepository.findById(2L)).thenReturn(Optional.of(homeAdminEntity));
        when(homeMemberRepository.existsByHomeIdAndUserId(10L, 4L)).thenReturn(false);
        when(homeMemberRepository.saveAndFlush(any(HomeMemberEntity.class))).thenAnswer(inv -> {
            HomeMemberEntity m = inv.getArgument(0);
            m.setId(50L);
            m.setJoinedAt(Instant.now());
            return m;
        });

        HomeJoinRequestEntity pendingReq = HomeJoinRequestEntity.builder()
                .id(77L).home(sampleHome).user(outsiderEntity).status(JoinRequestStatus.PENDING).build();
        when(homeJoinRequestRepository.findByHomeIdAndUserIdAndStatus(10L, 4L, JoinRequestStatus.PENDING))
                .thenReturn(Optional.of(pendingReq));

        HomeMemberResponse added = homeService.addMember(
                homeAdminPrincipal,
                10L,
                AddHomeMemberRequest.builder().usernameOrEmail("outsider").homeRole(HomeRole.MEMBER).build()
        );
        assertEquals(4L, added.getUserId());
        assertEquals(HomeRole.MEMBER, added.getHomeRole());
        assertEquals(JoinRequestStatus.APPROVED, pendingReq.getStatus());
        verify(homeJoinRequestRepository).save(pendingReq);

        // Sole ADMIN cannot demote, be removed, or leave
        HomeMemberEntity soleAdminMembership = HomeMemberEntity.builder()
                .id(20L).home(sampleHome).user(homeAdminEntity).homeRole(HomeRole.ADMIN).build();
        when(homeMemberRepository.findByHomeIdAndUserId(10L, 2L)).thenReturn(Optional.of(soleAdminMembership));
        when(homeMemberRepository.countByHomeIdAndHomeRole(10L, HomeRole.ADMIN)).thenReturn(1L);

        assertThrows(BadRequestException.class, () -> homeService.updateMemberRole(
                homeAdminPrincipal, 10L, 2L,
                UpdateHomeMemberRoleRequest.builder().homeRole(HomeRole.MEMBER).build()
        ));
        assertThrows(BadRequestException.class, () -> homeService.removeMember(homeAdminPrincipal, 10L, 2L));
        assertThrows(BadRequestException.class, () -> homeService.leaveHome(homeAdminPrincipal, 10L));

        // When 2 ADMINs exist and primary owner leaves, home.owner shifts to remaining ADMIN
        HomeMemberEntity secondAdminMembership = HomeMemberEntity.builder()
                .id(21L).home(sampleHome).user(memberEntity).homeRole(HomeRole.ADMIN).build();
        when(homeMemberRepository.countByHomeIdAndHomeRole(10L, HomeRole.ADMIN)).thenReturn(2L);
        when(homeMemberRepository.findByHomeIdAndHomeRoleOrderByJoinedAtAscIdAsc(10L, HomeRole.ADMIN))
                .thenReturn(List.of(soleAdminMembership, secondAdminMembership));
        when(homeRepository.saveAndFlush(any(HomeEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        homeService.leaveHome(homeAdminPrincipal, 10L);

        assertEquals(3L, sampleHome.getOwner().getId());
        verify(homeMemberRepository).delete(soleAdminMembership);
    }

    @Test
    void joinRequestWorkflow_SubmitDuplicateCancelRejectAndApprove() {
        when(homeRepository.findById(10L)).thenReturn(Optional.of(sampleHome));
        when(homeRepository.findByInviteCode("ABCD1234")).thenReturn(Optional.of(sampleHome));
        when(userRepository.findById(4L)).thenReturn(Optional.of(outsiderEntity));
        when(userRepository.findById(2L)).thenReturn(Optional.of(homeAdminEntity));

        // Submit by homeId
        when(homeMemberRepository.existsByHomeIdAndUserId(10L, 4L)).thenReturn(false);
        when(homeJoinRequestRepository.existsByHomeIdAndUserIdAndStatus(10L, 4L, JoinRequestStatus.PENDING))
                .thenReturn(false);
        when(homeJoinRequestRepository.saveAndFlush(any(HomeJoinRequestEntity.class))).thenAnswer(inv -> {
            HomeJoinRequestEntity jr = inv.getArgument(0);
            if (jr.getId() == null) {
                jr.setId(90L);
            }
            jr.setCreatedAt(Instant.now());
            jr.setUpdatedAt(Instant.now());
            return jr;
        });

        HomeJoinRequestResponse submitted = homeService.createJoinRequest(
                outsiderPrincipal, 10L, CreateJoinRequest.builder().message("Xin vào").build()
        );
        assertEquals(JoinRequestStatus.PENDING, submitted.getStatus());

        // Duplicate PENDING blocked -> 409
        when(homeJoinRequestRepository.existsByHomeIdAndUserIdAndStatus(10L, 4L, JoinRequestStatus.PENDING))
                .thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> homeService.createJoinRequestByCode(
                outsiderPrincipal,
                CreateJoinRequestByCodeRequest.builder().inviteCode("abcd1234").message("Dup").build()
        ));

        // Cancel own PENDING request
        HomeJoinRequestEntity pendingEntity = HomeJoinRequestEntity.builder()
                .id(90L).home(sampleHome).user(outsiderEntity).status(JoinRequestStatus.PENDING).build();
        when(homeJoinRequestRepository.findDetailByIdAndUserId(90L, 4L)).thenReturn(Optional.of(pendingEntity));
        HomeJoinRequestResponse cancelled = homeService.cancelMyJoinRequest(outsiderPrincipal, 90L);
        assertEquals(JoinRequestStatus.CANCELLED, cancelled.getStatus());

        // Reject request
        HomeJoinRequestEntity secondPending = HomeJoinRequestEntity.builder()
                .id(91L).home(sampleHome).user(outsiderEntity).status(JoinRequestStatus.PENDING).build();
        when(homeJoinRequestRepository.findDetailByIdAndHomeId(91L, 10L)).thenReturn(Optional.of(secondPending));

        HomeJoinRequestResponse rejected = homeService.rejectJoinRequest(
                homeAdminPrincipal, 10L, 91L, ReviewJoinRequest.builder().reviewNote("Không hợp lệ").build()
        );
        assertEquals(JoinRequestStatus.REJECTED, rejected.getStatus());
        assertEquals(2L, rejected.getReviewedBy().getId());

        // Approve request adds MEMBER
        HomeJoinRequestEntity thirdPending = HomeJoinRequestEntity.builder()
                .id(92L).home(sampleHome).user(outsiderEntity).status(JoinRequestStatus.PENDING).build();
        when(homeJoinRequestRepository.findDetailByIdAndHomeId(92L, 10L)).thenReturn(Optional.of(thirdPending));

        HomeJoinRequestResponse approved = homeService.approveJoinRequest(
                homeAdminPrincipal, 10L, 92L, ReviewJoinRequest.builder().reviewNote("Welcome").build()
        );
        assertEquals(JoinRequestStatus.APPROVED, approved.getStatus());

        ArgumentCaptor<HomeMemberEntity> newMemberCaptor = ArgumentCaptor.forClass(HomeMemberEntity.class);
        verify(homeMemberRepository).save(newMemberCaptor.capture());
        assertEquals(4L, newMemberCaptor.getValue().getUser().getId());
        assertEquals(HomeRole.MEMBER, newMemberCaptor.getValue().getHomeRole());
    }

    @Test
    void userService_CreateUpdateDeactivateDeleteAndLookupGuards() {
        // Create user
        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(userRepository.existsByEmail("new@smarthome.local")).thenReturn(false);
        when(passwordEncoder.encode("Password@123")).thenReturn("encoded");
        when(userRepository.saveAndFlush(any(UserEntity.class))).thenAnswer(inv -> {
            UserEntity u = inv.getArgument(0);
            if (u.getId() == null) {
                u.setId(5L);
            }
            if (u.getCreatedAt() == null) {
                u.setCreatedAt(Instant.now());
            }
            return u;
        });

        UserProfileResponse created = userService.createUser(sysAdminPrincipal, CreateUserRequest.builder()
                .username("newuser").email("NEW@smarthome.local")
                .password("Password@123").fullName("New User").build());
        assertEquals(SystemRole.ROLE_USER, created.getSystemRole());
        assertTrue(created.getIsActive());

        // Self-deactivate and self-delete blocked
        when(userRepository.findById(1L)).thenReturn(Optional.of(sysAdminEntity));
        assertThrows(BadRequestException.class, () -> userService.updateUser(
                sysAdminPrincipal, 1L, AdminUpdateUserRequest.builder().isActive(false).build()
        ));
        assertThrows(BadRequestException.class, () -> userService.deleteUser(sysAdminPrincipal, 1L));

        // Promoting home member to ROLE_ADMIN blocked
        when(userRepository.findById(3L)).thenReturn(Optional.of(memberEntity));
        when(homeMemberRepository.existsByUserId(3L)).thenReturn(true);
        assertThrows(BadRequestException.class, () -> userService.updateUser(
                sysAdminPrincipal, 3L, AdminUpdateUserRequest.builder().systemRole(SystemRole.ROLE_ADMIN).build()
        ));

        // Deactivating user revokes refresh tokens
        when(userRepository.findById(4L)).thenReturn(Optional.of(outsiderEntity));
        when(homeMemberRepository.findByUserId(4L)).thenReturn(List.of());
        UserProfileResponse deactivated = userService.updateUser(
                sysAdminPrincipal, 4L, AdminUpdateUserRequest.builder().isActive(false).build()
        );
        assertFalse(deactivated.getIsActive());
        verify(refreshTokenRepository).revokeAllByUserId(4L);

        // Deleting sole home ADMIN blocked
        when(userRepository.findById(2L)).thenReturn(Optional.of(homeAdminEntity));
        HomeMemberEntity soleAdminMembership = HomeMemberEntity.builder()
                .id(20L).home(sampleHome).user(homeAdminEntity).homeRole(HomeRole.ADMIN).build();
        when(homeMemberRepository.findByUserId(2L)).thenReturn(List.of(soleAdminMembership));
        when(homeMemberRepository.countByHomeIdAndHomeRole(10L, HomeRole.ADMIN)).thenReturn(1L);
        assertThrows(BadRequestException.class, () -> userService.deleteUser(sysAdminPrincipal, 2L));

        // Deleting non-sole home ADMIN reassigns home.owner first
        HomeMemberEntity replacementAdminMembership = HomeMemberEntity.builder()
                .id(21L).home(sampleHome).user(memberEntity).homeRole(HomeRole.ADMIN).build();
        when(homeMemberRepository.countByHomeIdAndHomeRole(10L, HomeRole.ADMIN)).thenReturn(2L);
        when(homeRepository.findByOwnerId(2L)).thenReturn(List.of(sampleHome));
        when(homeMemberRepository.findByHomeIdAndHomeRoleOrderByJoinedAtAscIdAsc(10L, HomeRole.ADMIN))
                .thenReturn(List.of(soleAdminMembership, replacementAdminMembership));

        userService.deleteUser(sysAdminPrincipal, 2L);
        assertEquals(3L, sampleHome.getOwner().getId());
        verify(userRepository).delete(homeAdminEntity);

        // Lookup hides ROLE_ADMIN and returns active ROLE_USER
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(sysAdminEntity));
        assertThrows(ResourceNotFoundException.class, () -> userService.lookupActiveResident("admin"));

        when(userRepository.findByUsername("member")).thenReturn(Optional.of(memberEntity));
        UserSummaryResponse found = userService.lookupActiveResident("member");
        assertEquals(3L, found.getId());
        assertEquals("member", found.getUsername());
    }
}
