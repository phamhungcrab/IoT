package vn.edu.hust.smarthome.service;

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
import vn.edu.hust.smarthome.dto.home.AddHomeMemberRequest;
import vn.edu.hust.smarthome.dto.home.CreateHomeRequest;
import vn.edu.hust.smarthome.dto.home.CreateJoinRequest;
import vn.edu.hust.smarthome.dto.home.CreateJoinRequestByCodeRequest;
import vn.edu.hust.smarthome.dto.home.HomeJoinRequestResponse;
import vn.edu.hust.smarthome.dto.home.HomeLookupResponse;
import vn.edu.hust.smarthome.dto.home.HomeMemberResponse;
import vn.edu.hust.smarthome.dto.home.HomeResponse;
import vn.edu.hust.smarthome.dto.home.ReviewJoinRequest;
import vn.edu.hust.smarthome.dto.home.UpdateHomeMemberRoleRequest;
import vn.edu.hust.smarthome.dto.home.UpdateHomeRequest;
import vn.edu.hust.smarthome.dto.user.UserSummaryResponse;
import vn.edu.hust.smarthome.entity.AutomationConfigEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.HomeJoinRequestEntity;
import vn.edu.hust.smarthome.entity.HomeMemberEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.EnvAutomationMode;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.entity.enums.JoinRequestStatus;
import vn.edu.hust.smarthome.entity.enums.SecurityMode;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.exception.ForbiddenException;
import vn.edu.hust.smarthome.repository.AutomationConfigRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeJoinRequestRepository;
import vn.edu.hust.smarthome.repository.HomeMemberRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RoomRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.HomePermissionService;
import vn.edu.hust.smarthome.security.UserPrincipal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HomeService {

    private final HomeRepository homeRepository;
    private final HomeMemberRepository homeMemberRepository;
    private final HomeJoinRequestRepository homeJoinRequestRepository;
    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final DeviceRepository deviceRepository;
    private final AutomationConfigRepository automationConfigRepository;
    private final HomePermissionService homePermissionService;

    @Transactional
    public HomeResponse createHome(UserPrincipal currentUser, CreateHomeRequest request) {
        UserEntity adminUser = findUserOrThrow(request.getAdminUserId());
        validateResidentUser(adminUser, "home.error.admin_must_be_role_user");

        Set<Long> memberIds = new LinkedHashSet<>();
        if (request.getMemberUserIds() != null) {
            for (Long memberId : request.getMemberUserIds()) {
                if (memberId != null && !memberId.equals(adminUser.getId())) {
                    memberIds.add(memberId);
                }
            }
        }

        List<UserEntity> memberUsers = new ArrayList<>();
        for (Long memberId : memberIds) {
            UserEntity memberUser = findUserOrThrow(memberId);
            validateResidentUser(memberUser, "home.error.member_must_be_role_user");
            memberUsers.add(memberUser);
        }

        String inviteCode = generateUniqueInviteCode();
        HomeEntity home = homeRepository.saveAndFlush(HomeEntity.builder()
                .name(request.getName().trim())
                .address(trimToNull(request.getAddress()))
                .tbCustomerId(trimToNull(request.getTbCustomerId()))
                .owner(adminUser)
                .inviteCode(inviteCode)
                .build());

        homeMemberRepository.save(HomeMemberEntity.builder()
                .home(home)
                .user(adminUser)
                .homeRole(HomeRole.ADMIN)
                .build());

        for (UserEntity memberUser : memberUsers) {
            homeMemberRepository.save(HomeMemberEntity.builder()
                    .home(home)
                    .user(memberUser)
                    .homeRole(HomeRole.MEMBER)
                    .build());
        }

        automationConfigRepository.save(AutomationConfigEntity.builder()
                .home(home)
                .securityMode(SecurityMode.HOME)
                .envAutomationMode(EnvAutomationMode.AUTO)
                .tempHighThreshold(30.0)
                .tempLowThreshold(28.0)
                .lightLowThreshold(100.0)
                .lightHighThreshold(150.0)
                .telemetryIntervalSec(5)
                .updatedBy(adminUser)
                .build());

        return toHomeResponse(home, currentUser, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<HomeResponse> listHomes(
            UserPrincipal currentUser,
            String keyword,
            Long adminUserId,
            Pageable pageable
    ) {
        boolean isSystemAdmin = isSystemAdmin(currentUser);
        List<Long> allowedHomeIds = null;
        if (!isSystemAdmin) {
            allowedHomeIds = homePermissionService.getAccessibleHomeIds(currentUser);
            if (allowedHomeIds.isEmpty()) {
                return PageResponse.empty(pageable.getPageNumber(), pageable.getPageSize());
            }
        }

        final List<Long> scopedHomeIds = allowedHomeIds;
        Specification<HomeEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (scopedHomeIds != null) {
                predicates.add(root.get("id").in(scopedHomeIds));
            }
            if (isSystemAdmin && adminUserId != null) {
                predicates.add(cb.equal(root.get("owner").get("id"), adminUserId));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("address"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<HomeEntity> page = homeRepository.findAll(spec, pageable);
        if (page.isEmpty()) {
            return PageResponse.empty(pageable.getPageNumber(), pageable.getPageSize());
        }

        Map<Long, HomeRole> myRolesByHome = homeMemberRepository.findByUserId(currentUser.getId())
                .stream()
                .collect(Collectors.toMap(hm -> hm.getHome().getId(), HomeMemberEntity::getHomeRole, (a, b) -> a));

        List<HomeResponse> items = page.getContent().stream()
                .map(home -> toHomeResponse(home, currentUser, myRolesByHome.get(home.getId())))
                .toList();

        return PageResponse.of(items, page);
    }

    @Transactional(readOnly = true)
    public HomeLookupResponse lookupHome(UserPrincipal currentUser, Long homeId, String inviteCode) {
        HomeEntity home;
        if (homeId != null) {
            home = findHomeOrThrow(homeId);
        } else if (inviteCode != null && !inviteCode.isBlank()) {
            String normalizedCode = inviteCode.trim().toUpperCase(Locale.ROOT);
            home = homeRepository.findByInviteCode(normalizedCode)
                    .orElseThrow(() -> new ResourceNotFoundException("Home", "invite_code", normalizedCode));
        } else {
            throw new BadRequestException("home.error.lookup_param_required");
        }

        boolean alreadyMember = homeMemberRepository.existsByHomeIdAndUserId(home.getId(), currentUser.getId());
        boolean hasPendingRequest = homeJoinRequestRepository.existsByHomeIdAndUserIdAndStatus(
                home.getId(), currentUser.getId(), JoinRequestStatus.PENDING);

        return HomeLookupResponse.builder()
                .id(home.getId())
                .name(home.getName())
                .primaryAdminName(home.getOwner().getFullName())
                .alreadyMember(alreadyMember)
                .hasPendingRequest(hasPendingRequest)
                .build();
    }

    @Transactional(readOnly = true)
    public HomeResponse getHome(UserPrincipal currentUser, Long homeId) {
        HomeEntity home = findHomeOrThrow(homeId);
        HomeRole myRole = homePermissionService.getHomeRole(currentUser.getId(), homeId).orElse(null);
        return toHomeResponse(home, currentUser, myRole);
    }

    @Transactional
    public HomeResponse updateHome(UserPrincipal currentUser, Long homeId, UpdateHomeRequest request) {
        HomeEntity home = findHomeOrThrow(homeId);
        boolean isSystemAdmin = isSystemAdmin(currentUser);

        if (request.getName() != null && !request.getName().isBlank()) {
            home.setName(request.getName().trim());
        }

        if (request.getAddress() != null) {
            home.setAddress(trimToNull(request.getAddress()));
        }

        if (isSystemAdmin && request.getTbCustomerId() != null) {
            home.setTbCustomerId(trimToNull(request.getTbCustomerId()));
        }

        if (isSystemAdmin && request.getAdminUserId() != null) {
            UserEntity newAdmin = findUserOrThrow(request.getAdminUserId());
            validateResidentUser(newAdmin, "home.error.admin_must_be_role_user");
            home.setOwner(newAdmin);

            HomeMemberEntity membership = homeMemberRepository.findByHomeIdAndUserId(homeId, newAdmin.getId())
                    .orElseGet(() -> HomeMemberEntity.builder()
                            .home(home)
                            .user(newAdmin)
                            .build());
            membership.setHomeRole(HomeRole.ADMIN);
            homeMemberRepository.save(membership);
        }

        HomeEntity updated = homeRepository.saveAndFlush(home);
        HomeRole myRole = homePermissionService.getHomeRole(currentUser.getId(), homeId).orElse(null);
        return toHomeResponse(updated, currentUser, myRole);
    }

    @Transactional
    public void deleteHome(UserPrincipal currentUser, Long homeId) {
        HomeEntity home = findHomeOrThrow(homeId);
        homeRepository.delete(home);
    }

    @Transactional
    public HomeResponse regenerateInviteCode(UserPrincipal currentUser, Long homeId) {
        HomeEntity home = findHomeOrThrow(homeId);
        home.setInviteCode(generateUniqueInviteCode());
        HomeEntity updated = homeRepository.saveAndFlush(home);
        HomeRole myRole = homePermissionService.getHomeRole(currentUser.getId(), homeId).orElse(null);
        return toHomeResponse(updated, currentUser, myRole);
    }

    @Transactional(readOnly = true)
    public List<HomeMemberResponse> listMembers(UserPrincipal currentUser, Long homeId) {
        findHomeOrThrow(homeId);
        return homeMemberRepository.findByHomeIdWithUser(homeId).stream()
                .map(this::toHomeMemberResponse)
                .toList();
    }

    @Transactional
    public HomeMemberResponse addMember(UserPrincipal currentUser, Long homeId, AddHomeMemberRequest request) {
        HomeEntity home = findHomeOrThrow(homeId);

        UserEntity targetUser = resolveMemberTargetUser(request);
        validateResidentUser(targetUser, "home.error.member_must_be_role_user");

        if (homeMemberRepository.existsByHomeIdAndUserId(homeId, targetUser.getId())) {
            throw new DuplicateResourceException("home.error.member_already_exists", targetUser.getUsername());
        }

        HomeRole assignedRole = request.getHomeRole() != null ? request.getHomeRole() : HomeRole.MEMBER;
        HomeMemberEntity saved = homeMemberRepository.saveAndFlush(HomeMemberEntity.builder()
                .home(home)
                .user(targetUser)
                .homeRole(assignedRole)
                .build());

        UserEntity reviewer = findUserOrThrow(currentUser.getId());
        homeJoinRequestRepository.findByHomeIdAndUserIdAndStatus(homeId, targetUser.getId(), JoinRequestStatus.PENDING)
                .ifPresent(pending -> {
                    pending.setStatus(JoinRequestStatus.APPROVED);
                    pending.setReviewedBy(reviewer);
                    pending.setReviewedAt(Instant.now());
                    homeJoinRequestRepository.save(pending);
                });

        return toHomeMemberResponse(saved);
    }

    @Transactional
    public HomeMemberResponse updateMemberRole(
            UserPrincipal currentUser,
            Long homeId,
            Long userId,
            UpdateHomeMemberRoleRequest request
    ) {
        HomeEntity home = findHomeOrThrow(homeId);

        HomeMemberEntity member = homeMemberRepository.findByHomeIdAndUserId(homeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("HomeMember", "user_id", userId));

        HomeRole newRole = request.getHomeRole();
        if (member.getHomeRole() == HomeRole.ADMIN && newRole == HomeRole.MEMBER) {
            ensureAnotherAdminExistsAndReassignOwner(home, userId);
        }

        member.setHomeRole(newRole);
        HomeMemberEntity updated = homeMemberRepository.saveAndFlush(member);
        return toHomeMemberResponse(updated);
    }

    @Transactional
    public void removeMember(UserPrincipal currentUser, Long homeId, Long userId) {
        HomeEntity home = findHomeOrThrow(homeId);

        HomeMemberEntity member = homeMemberRepository.findByHomeIdAndUserId(homeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("HomeMember", "user_id", userId));

        if (member.getHomeRole() == HomeRole.ADMIN) {
            ensureAnotherAdminExistsAndReassignOwner(home, userId);
        }

        homeMemberRepository.delete(member);
    }

    @Transactional
    public void leaveHome(UserPrincipal currentUser, Long homeId) {
        HomeEntity home = findHomeOrThrow(homeId);
        HomeMemberEntity member = homeMemberRepository.findByHomeIdAndUserId(homeId, currentUser.getId())
                .orElseThrow(() -> new ForbiddenException("error.access_denied"));

        if (member.getHomeRole() == HomeRole.ADMIN) {
            ensureAnotherAdminExistsAndReassignOwner(home, currentUser.getId());
        }

        homeMemberRepository.delete(member);
    }

    @Transactional
    public HomeJoinRequestResponse createJoinRequest(
            UserPrincipal currentUser,
            Long homeId,
            CreateJoinRequest request
    ) {
        HomeEntity home = findHomeOrThrow(homeId);
        String message = request != null ? request.getMessage() : null;
        return createJoinRequestInternal(currentUser, home, message);
    }

    @Transactional
    public HomeJoinRequestResponse createJoinRequestByCode(
            UserPrincipal currentUser,
            CreateJoinRequestByCodeRequest request
    ) {
        String normalizedCode = request.getInviteCode().trim().toUpperCase(Locale.ROOT);
        HomeEntity home = homeRepository.findByInviteCode(normalizedCode)
                .orElseThrow(() -> new ResourceNotFoundException("Home", "invite_code", normalizedCode));
        return createJoinRequestInternal(currentUser, home, request.getMessage());
    }

    @Transactional(readOnly = true)
    public PageResponse<HomeJoinRequestResponse> listHomeJoinRequests(
            UserPrincipal currentUser,
            Long homeId,
            JoinRequestStatus status,
            Pageable pageable
    ) {
        findHomeOrThrow(homeId);

        Specification<HomeJoinRequestEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("home").get("id"), homeId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<HomeJoinRequestEntity> page = homeJoinRequestRepository.findAll(spec, pageable);
        if (page.isEmpty()) {
            return PageResponse.empty(pageable.getPageNumber(), pageable.getPageSize());
        }

        List<HomeJoinRequestResponse> items = page.getContent().stream()
                .map(this::toJoinRequestResponse)
                .toList();
        return PageResponse.of(items, page);
    }

    @Transactional
    public HomeJoinRequestResponse approveJoinRequest(
            UserPrincipal currentUser,
            Long homeId,
            Long requestId,
            ReviewJoinRequest request
    ) {
        HomeEntity home = findHomeOrThrow(homeId);

        HomeJoinRequestEntity joinRequest = homeJoinRequestRepository.findDetailByIdAndHomeId(requestId, homeId)
                .orElseThrow(() -> new ResourceNotFoundException("HomeJoinRequest", "id", requestId));

        if (joinRequest.getStatus() != JoinRequestStatus.PENDING) {
            throw new BadRequestException("home.join_request.not_pending");
        }

        UserEntity requester = joinRequest.getUser();
        if (!Boolean.TRUE.equals(requester.getIsActive())) {
            throw new BadRequestException("home.error.inactive_user");
        }

        UserEntity reviewer = findUserOrThrow(currentUser.getId());
        joinRequest.setStatus(JoinRequestStatus.APPROVED);
        joinRequest.setReviewNote(request != null ? trimToNull(request.getReviewNote()) : null);
        joinRequest.setReviewedBy(reviewer);
        joinRequest.setReviewedAt(Instant.now());

        if (!homeMemberRepository.existsByHomeIdAndUserId(homeId, requester.getId())) {
            homeMemberRepository.save(HomeMemberEntity.builder()
                    .home(home)
                    .user(requester)
                    .homeRole(HomeRole.MEMBER)
                    .build());
        }

        HomeJoinRequestEntity saved = homeJoinRequestRepository.saveAndFlush(joinRequest);
        return toJoinRequestResponse(saved);
    }

    @Transactional
    public HomeJoinRequestResponse rejectJoinRequest(
            UserPrincipal currentUser,
            Long homeId,
            Long requestId,
            ReviewJoinRequest request
    ) {
        findHomeOrThrow(homeId);

        HomeJoinRequestEntity joinRequest = homeJoinRequestRepository.findDetailByIdAndHomeId(requestId, homeId)
                .orElseThrow(() -> new ResourceNotFoundException("HomeJoinRequest", "id", requestId));

        if (joinRequest.getStatus() != JoinRequestStatus.PENDING) {
            throw new BadRequestException("home.join_request.not_pending");
        }

        UserEntity reviewer = findUserOrThrow(currentUser.getId());
        joinRequest.setStatus(JoinRequestStatus.REJECTED);
        joinRequest.setReviewNote(request != null ? trimToNull(request.getReviewNote()) : null);
        joinRequest.setReviewedBy(reviewer);
        joinRequest.setReviewedAt(Instant.now());

        HomeJoinRequestEntity saved = homeJoinRequestRepository.saveAndFlush(joinRequest);
        return toJoinRequestResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<HomeJoinRequestResponse> listMyJoinRequests(
            UserPrincipal currentUser,
            JoinRequestStatus status,
            Pageable pageable
    ) {
        Specification<HomeJoinRequestEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("user").get("id"), currentUser.getId()));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<HomeJoinRequestEntity> page = homeJoinRequestRepository.findAll(spec, pageable);
        if (page.isEmpty()) {
            return PageResponse.empty(pageable.getPageNumber(), pageable.getPageSize());
        }

        List<HomeJoinRequestResponse> items = page.getContent().stream()
                .map(this::toJoinRequestResponse)
                .toList();
        return PageResponse.of(items, page);
    }

    @Transactional
    public HomeJoinRequestResponse cancelMyJoinRequest(UserPrincipal currentUser, Long requestId) {
        HomeJoinRequestEntity joinRequest = homeJoinRequestRepository.findDetailByIdAndUserId(requestId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("HomeJoinRequest", "id", requestId));

        if (joinRequest.getStatus() != JoinRequestStatus.PENDING) {
            throw new BadRequestException("home.join_request.not_pending");
        }

        joinRequest.setStatus(JoinRequestStatus.CANCELLED);
        HomeJoinRequestEntity saved = homeJoinRequestRepository.saveAndFlush(joinRequest);
        return toJoinRequestResponse(saved);
    }

    private HomeJoinRequestResponse createJoinRequestInternal(
            UserPrincipal currentUser,
            HomeEntity home,
            String message
    ) {
        UserEntity requester = findUserOrThrow(currentUser.getId());
        if (homeMemberRepository.existsByHomeIdAndUserId(home.getId(), requester.getId())) {
            throw new DuplicateResourceException("home.join_request.already_member");
        }

        if (homeJoinRequestRepository.existsByHomeIdAndUserIdAndStatus(
                home.getId(), requester.getId(), JoinRequestStatus.PENDING)) {
            throw new DuplicateResourceException("home.join_request.already_pending");
        }

        HomeJoinRequestEntity saved = homeJoinRequestRepository.saveAndFlush(HomeJoinRequestEntity.builder()
                .home(home)
                .user(requester)
                .status(JoinRequestStatus.PENDING)
                .message(trimToNull(message))
                .build());

        return toJoinRequestResponse(saved);
    }

    private void ensureAnotherAdminExistsAndReassignOwner(HomeEntity home, Long removedOrDemotedAdminId) {
        long adminCount = homeMemberRepository.countByHomeIdAndHomeRole(home.getId(), HomeRole.ADMIN);
        if (adminCount <= 1) {
            throw new BadRequestException("home.error.last_admin_required");
        }

        if (home.getOwner().getId().equals(removedOrDemotedAdminId)) {
            UserEntity replacementAdmin = homeMemberRepository
                    .findByHomeIdAndHomeRoleOrderByJoinedAtAscIdAsc(home.getId(), HomeRole.ADMIN)
                    .stream()
                    .map(HomeMemberEntity::getUser)
                    .filter(u -> !u.getId().equals(removedOrDemotedAdminId))
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException("home.error.last_admin_required"));
            home.setOwner(replacementAdmin);
            homeRepository.saveAndFlush(home);
        }
    }

    private UserEntity resolveMemberTargetUser(AddHomeMemberRequest request) {
        if (request.getUserId() != null) {
            return findUserOrThrow(request.getUserId());
        }
        if (request.getUsernameOrEmail() != null && !request.getUsernameOrEmail().isBlank()) {
            String identifier = request.getUsernameOrEmail().trim();
            return userRepository.findByUsername(identifier)
                    .or(() -> userRepository.findByEmail(identifier.toLowerCase(Locale.ROOT)))
                    .orElseThrow(() -> new ResourceNotFoundException("User", "identifier", identifier));
        }
        throw new BadRequestException("home.error.member_identifier_required");
    }

    private void validateResidentUser(UserEntity user, String roleErrorKey) {
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new BadRequestException("home.error.inactive_user");
        }
        if (user.getSystemRole() != SystemRole.ROLE_USER) {
            throw new BadRequestException(roleErrorKey);
        }
    }

    private HomeEntity findHomeOrThrow(Long homeId) {
        return homeRepository.findById(homeId)
                .orElseThrow(() -> new ResourceNotFoundException("Home", "id", homeId));
    }

    private UserEntity findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
    }

    private String generateUniqueInviteCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            String candidate = HomeEntity.generateInviteCode();
            if (!homeRepository.existsByInviteCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Failed to generate unique home invite code");
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean isSystemAdmin(UserPrincipal user) {
        return user != null && user.getSystemRole() == SystemRole.ROLE_ADMIN;
    }

    private HomeResponse toHomeResponse(HomeEntity home, UserPrincipal currentUser, HomeRole myHomeRole) {
        boolean canSeeInviteCode = isSystemAdmin(currentUser)
                || myHomeRole == HomeRole.ADMIN;

        return HomeResponse.builder()
                .id(home.getId())
                .name(home.getName())
                .address(home.getAddress())
                .primaryAdmin(UserSummaryResponse.from(home.getOwner()))
                .inviteCode(canSeeInviteCode ? home.getInviteCode() : null)
                .tbCustomerId(home.getTbCustomerId())
                .myHomeRole(myHomeRole)
                .memberCount(homeMemberRepository.countByHomeId(home.getId()))
                .roomCount(roomRepository.countByHomeId(home.getId()))
                .deviceCount(deviceRepository.countByHomeId(home.getId()))
                .createdAt(home.getCreatedAt())
                .updatedAt(home.getUpdatedAt())
                .build();
    }

    private HomeMemberResponse toHomeMemberResponse(HomeMemberEntity member) {
        UserEntity user = member.getUser();
        return HomeMemberResponse.builder()
                .id(member.getId())
                .homeId(member.getHome().getId())
                .userId(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .homeRole(member.getHomeRole())
                .joinedAt(member.getJoinedAt())
                .build();
    }

    private HomeJoinRequestResponse toJoinRequestResponse(HomeJoinRequestEntity joinRequest) {
        return HomeJoinRequestResponse.builder()
                .id(joinRequest.getId())
                .homeId(joinRequest.getHome().getId())
                .homeName(joinRequest.getHome().getName())
                .user(UserSummaryResponse.from(joinRequest.getUser()))
                .status(joinRequest.getStatus())
                .message(joinRequest.getMessage())
                .reviewNote(joinRequest.getReviewNote())
                .reviewedBy(UserSummaryResponse.from(joinRequest.getReviewedBy()))
                .reviewedAt(joinRequest.getReviewedAt())
                .createdAt(joinRequest.getCreatedAt())
                .updatedAt(joinRequest.getUpdatedAt())
                .build();
    }
}
