package vn.edu.hust.smarthome.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.edu.hust.smarthome.entity.HomeMemberEntity;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.exception.ForbiddenException;
import vn.edu.hust.smarthome.repository.HomeMemberRepository;

import java.util.List;
import java.util.Set;

@Component("homePerm")
@RequiredArgsConstructor
public class HomePermissionService {

    private static final Set<HomeRole> MANAGE_ROLES = Set.of(HomeRole.OWNER, HomeRole.ADMIN);

    private final HomeMemberRepository homeMemberRepository;

    public boolean isSystemAdmin(UserPrincipal user) {
        return user != null && user.getSystemRole() == SystemRole.ROLE_ADMIN;
    }

    public List<Long> getAccessibleHomeIds(UserPrincipal user) {
        if (user == null) {
            return List.of();
        }
        return homeMemberRepository.findByUserId(user.getId()).stream()
                .map(member -> member.getHome().getId())
                .distinct()
                .toList();
    }

    public boolean canAccessHome(UserPrincipal user, Long homeId) {
        if (user == null || homeId == null) {
            return false;
        }
        if (isSystemAdmin(user)) {
            return true;
        }
        return homeMemberRepository.findByHomeIdAndUserId(homeId, user.getId()).isPresent();
    }

    public boolean canManageHome(UserPrincipal user, Long homeId) {
        if (user == null || homeId == null) {
            return false;
        }
        if (isSystemAdmin(user)) {
            return true;
        }
        return homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(homeId, user.getId(), MANAGE_ROLES);
    }

    public boolean isHomeOwner(UserPrincipal user, Long homeId) {
        if (user == null || homeId == null) {
            return false;
        }
        if (isSystemAdmin(user)) {
            return true;
        }
        return homeMemberRepository.findByHomeIdAndUserId(homeId, user.getId())
                .map(HomeMemberEntity::getHomeRole)
                .filter(role -> role == HomeRole.OWNER)
                .isPresent();
    }

    public void assertCanAccessHome(UserPrincipal user, Long homeId) {
        if (!canAccessHome(user, homeId)) {
            throw new ForbiddenException("error.access_denied");
        }
    }

    public void assertCanManageHome(UserPrincipal user, Long homeId) {
        if (!canManageHome(user, homeId)) {
            throw new ForbiddenException("error.access_denied");
        }
    }

    public void assertIsHomeOwner(UserPrincipal user, Long homeId) {
        if (!isHomeOwner(user, homeId)) {
            throw new ForbiddenException("error.access_denied");
        }
    }
}
