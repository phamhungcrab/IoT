package vn.edu.hust.smarthome.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.HomeMemberEntity;
import vn.edu.hust.smarthome.entity.enums.HomeRole;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeMemberRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component("homePerm")
@RequiredArgsConstructor
public class HomePermissionService {

    private static final Set<HomeRole> MANAGE_ROLES = Set.of(HomeRole.ADMIN);

    private final HomeRepository homeRepository;
    private final HomeMemberRepository homeMemberRepository;
    private final DeviceRepository deviceRepository;

    public List<Long> getAccessibleHomeIds(UserPrincipal user) {
        if (user == null) {
            return List.of();
        }
        return homeMemberRepository.findByUserId(user.getId()).stream()
                .map(member -> member.getHome().getId())
                .distinct()
                .toList();
    }

    public Optional<HomeRole> getHomeRole(Long userId, Long homeId) {
        if (userId == null || homeId == null) {
            return Optional.empty();
        }
        return homeMemberRepository.findByHomeIdAndUserId(homeId, userId)
                .map(HomeMemberEntity::getHomeRole);
    }

    @Transactional(readOnly = true)
    public boolean canAccessHome(UserPrincipal user, Long homeId) {
        if (user == null || homeId == null) {
            return false;
        }
        if (!homeRepository.existsById(homeId)) {
            throw new ResourceNotFoundException("Home", "id", homeId);
        }
        return homeMemberRepository.existsByHomeIdAndUserId(homeId, user.getId());
    }

    @Transactional(readOnly = true)
    public boolean canManageHome(UserPrincipal user, Long homeId) {
        if (user == null || homeId == null) {
            return false;
        }
        if (!homeRepository.existsById(homeId)) {
            throw new ResourceNotFoundException("Home", "id", homeId);
        }
        return homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(homeId, user.getId(), MANAGE_ROLES);
    }

    @Transactional(readOnly = true)
    public boolean canAccessDevice(UserPrincipal user, String deviceId) {
        if (user == null || deviceId == null) {
            return false;
        }
        DeviceEntity device = deviceRepository.findById(deviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", "id", deviceId));
        return homeMemberRepository.existsByHomeIdAndUserId(device.getHome().getId(), user.getId());
    }

    @Transactional(readOnly = true)
    public boolean canManageDevice(UserPrincipal user, String deviceId) {
        if (user == null || deviceId == null) {
            return false;
        }
        DeviceEntity device = deviceRepository.findById(deviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", "id", deviceId));
        return homeMemberRepository.existsByHomeIdAndUserIdAndHomeRoleIn(
                device.getHome().getId(), user.getId(), MANAGE_ROLES);
    }
}
