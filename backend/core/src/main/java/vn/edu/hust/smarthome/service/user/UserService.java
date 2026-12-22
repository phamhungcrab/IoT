package vn.edu.hust.smarthome.service.user;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.DuplicateResourceException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.dto.auth.HomeMembershipDto;
import vn.edu.hust.smarthome.dto.auth.UserProfileResponse;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.user.AdminUpdateUserRequest;
import vn.edu.hust.smarthome.dto.user.CreateUserRequest;
import vn.edu.hust.smarthome.dto.user.UpdateMyProfileRequest;
import vn.edu.hust.smarthome.dto.user.UserSummaryResponse;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.HomeMemberEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.HomeMemberRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.RefreshTokenRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.UserPrincipal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final HomeRepository homeRepository;
    private final HomeMemberRepository homeMemberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public PageResponse<UserProfileResponse> listUsers(
            UserPrincipal currentUser,
            SystemRole systemRole,
            Boolean isActive,
            String keyword,
            Pageable pageable
    ) {

        Specification<UserEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (systemRole != null) {
                predicates.add(cb.equal(root.get("systemRole"), systemRole));
            }
            if (isActive != null) {
                predicates.add(cb.equal(root.get("isActive"), isActive));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("username")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("fullName")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<UserEntity> page = userRepository.findAll(spec, pageable);
        if (page.isEmpty()) {
            return PageResponse.empty(pageable.getPageNumber(), pageable.getPageSize());
        }

        List<Long> userIds = page.getContent().stream().map(UserEntity::getId).toList();
        Map<Long, List<HomeMembershipDto>> membershipsByUser = homeMemberRepository.findByUserIdInWithHome(userIds)
                .stream()
                .collect(Collectors.groupingBy(
                        hm -> hm.getUser().getId(),
                        Collectors.mapping(this::toHomeMembershipDto, Collectors.toList())
                ));

        List<UserProfileResponse> items = page.getContent().stream()
                .map(user -> toProfileResponse(user, membershipsByUser.getOrDefault(user.getId(), List.of())))
                .toList();

        return PageResponse.of(items, page);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getUser(UserPrincipal currentUser, Long userId) {
        UserEntity user = findUserOrThrow(userId);
        return buildUserProfile(user);
    }

    @Transactional
    public UserProfileResponse createUser(UserPrincipal currentUser, CreateUserRequest request) {

        String normalizedUsername = request.getUsername().trim();
        String normalizedEmail = request.getEmail().trim().toLowerCase();

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new DuplicateResourceException("auth.error.username_exists", normalizedUsername);
        }
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("auth.error.email_exists", normalizedEmail);
        }

        UserEntity saved = userRepository.saveAndFlush(UserEntity.builder()
                .username(normalizedUsername)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .systemRole(request.getSystemRole() != null ? request.getSystemRole() : SystemRole.ROLE_USER)
                .isActive(request.getIsActive() != null ? request.getIsActive() : Boolean.TRUE)
                .build());

        return toProfileResponse(saved, List.of());
    }

    @Transactional
    public UserProfileResponse updateUser(UserPrincipal currentUser, Long userId, AdminUpdateUserRequest request) {
        UserEntity user = findUserOrThrow(userId);

        if (user.getId().equals(currentUser.getId())) {
            if (Boolean.FALSE.equals(request.getIsActive())
                    || (request.getSystemRole() != null && request.getSystemRole() != SystemRole.ROLE_ADMIN)) {
                throw new BadRequestException("user.error.cannot_modify_self_role_or_status");
            }
        }

        if (request.getSystemRole() == SystemRole.ROLE_ADMIN
                && user.getSystemRole() != SystemRole.ROLE_ADMIN
                && homeMemberRepository.existsByUserId(userId)) {
            throw new BadRequestException("user.error.cannot_promote_home_member_to_system_admin");
        }

        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            String normalizedEmail = request.getEmail().trim().toLowerCase();
            if (userRepository.existsByEmailAndIdNot(normalizedEmail, user.getId())) {
                throw new DuplicateResourceException("auth.error.email_exists", normalizedEmail);
            }
            user.setEmail(normalizedEmail);
        }

        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            user.setFullName(request.getFullName().trim());
        }

        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
            refreshTokenRepository.revokeAllByUserId(user.getId());
        }

        if (request.getSystemRole() != null) {
            user.setSystemRole(request.getSystemRole());
        }

        if (request.getIsActive() != null) {
            user.setIsActive(request.getIsActive());
            if (Boolean.FALSE.equals(request.getIsActive())) {
                refreshTokenRepository.revokeAllByUserId(user.getId());
            }
        }

        UserEntity updated = userRepository.saveAndFlush(user);
        return buildUserProfile(updated);
    }

    @Transactional
    public void deleteUser(UserPrincipal currentUser, Long userId) {

        if (userId.equals(currentUser.getId())) {
            throw new BadRequestException("user.error.cannot_delete_self");
        }

        UserEntity target = findUserOrThrow(userId);
        List<HomeMemberEntity> memberships = homeMemberRepository.findByUserId(userId);

        for (HomeMemberEntity membership : memberships) {
            if (membership.getHomeRole() == HomeRole.ADMIN) {
                HomeEntity home = membership.getHome();
                long adminCount = homeMemberRepository.countByHomeIdAndHomeRole(home.getId(), HomeRole.ADMIN);
                if (adminCount <= 1) {
                    throw new BadRequestException("user.error.cannot_delete_sole_home_admin", home.getName());
                }
            }
        }

        List<HomeEntity> ownedHomes = homeRepository.findByOwnerId(userId);
        for (HomeEntity home : ownedHomes) {
            UserEntity replacementAdmin = homeMemberRepository
                    .findByHomeIdAndHomeRoleOrderByJoinedAtAscIdAsc(home.getId(), HomeRole.ADMIN)
                    .stream()
                    .map(HomeMemberEntity::getUser)
                    .filter(u -> !u.getId().equals(userId))
                    .findFirst()
                    .orElseThrow(() -> new BadRequestException("user.error.cannot_delete_sole_home_admin", home.getName()));
            home.setOwner(replacementAdmin);
            homeRepository.saveAndFlush(home);
        }

        refreshTokenRepository.revokeAllByUserId(userId);
        userRepository.delete(target);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getMyProfile(UserPrincipal currentUser) {
        UserEntity user = findUserOrThrow(currentUser.getId());
        return buildUserProfile(user);
    }

    @Transactional
    public UserProfileResponse updateMyProfile(UserPrincipal currentUser, UpdateMyProfileRequest request) {
        UserEntity user = findUserOrThrow(currentUser.getId());

        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            String normalizedEmail = request.getEmail().trim().toLowerCase();
            if (userRepository.existsByEmailAndIdNot(normalizedEmail, user.getId())) {
                throw new DuplicateResourceException("auth.error.email_exists", normalizedEmail);
            }
            user.setEmail(normalizedEmail);
        }

        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            user.setFullName(request.getFullName().trim());
        }

        UserEntity updated = userRepository.saveAndFlush(user);
        return buildUserProfile(updated);
    }

    @Transactional(readOnly = true)
    public UserSummaryResponse lookupActiveResident(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            throw new BadRequestException("user.error.lookup_identifier_required");
        }
        String trimmed = identifier.trim();
        UserEntity user = userRepository.findByUsername(trimmed)
                .or(() -> userRepository.findByEmail(trimmed.toLowerCase()))
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()) && u.getSystemRole() == SystemRole.ROLE_USER)
                .orElseThrow(() -> new ResourceNotFoundException("User", "identifier", trimmed));

        return UserSummaryResponse.from(user);
    }

    private UserEntity findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
    }

    private UserProfileResponse buildUserProfile(UserEntity user) {
        List<HomeMembershipDto> homes = homeMemberRepository.findByUserId(user.getId()).stream()
                .map(this::toHomeMembershipDto)
                .toList();
        return toProfileResponse(user, homes);
    }

    private HomeMembershipDto toHomeMembershipDto(HomeMemberEntity member) {
        return HomeMembershipDto.builder()
                .homeId(member.getHome().getId())
                .homeName(member.getHome().getName())
                .homeRole(member.getHomeRole())
                .build();
    }

    private UserProfileResponse toProfileResponse(UserEntity user, List<HomeMembershipDto> homes) {
        return UserProfileResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .systemRole(user.getSystemRole())
                .isActive(user.getIsActive())
                .createdAt(user.getCreatedAt())
                .homes(homes)
                .build();
    }
}
