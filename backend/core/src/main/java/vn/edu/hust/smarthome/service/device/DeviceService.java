package vn.edu.hust.smarthome.service.device;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.dto.common.PageResponse;
import vn.edu.hust.smarthome.dto.device.DeviceResponse;
import vn.edu.hust.smarthome.dto.device.PatchDeviceRequest;
import vn.edu.hust.smarthome.dto.device.UpdateDeviceRequest;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.DeviceLatestStateEntity;
import vn.edu.hust.smarthome.entity.RoomEntity;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.RoomRepository;
import vn.edu.hust.smarthome.security.HomePermissionService;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DeviceService {

    private final DeviceRepository deviceRepository;
    private final DeviceLatestStateRepository deviceLatestStateRepository;
    private final RoomRepository roomRepository;
    private final HomePermissionService homePermissionService;
    private final ThingsboardGateway thingsboardGateway;
    private final DeviceMetaCacheService deviceMetaCacheService;

    @Transactional(readOnly = true)
    public PageResponse<DeviceResponse> listDevices(
            UserPrincipal currentUser,
            Long homeId,
            Long roomId,
            DeviceType deviceType,
            ConnectionStatus connectionStatus,
            String keyword,
            Pageable pageable
    ) {
        List<Long> allowedHomeIds = null;
        if (currentUser != null && currentUser.getSystemRole() != SystemRole.ROLE_ADMIN && homeId == null) {
            allowedHomeIds = homePermissionService.getAccessibleHomeIds(currentUser);
            if (allowedHomeIds.isEmpty()) {
                return PageResponse.empty(pageable.getPageNumber(), pageable.getPageSize());
            }
        }

        final List<Long> scopedHomeIds = allowedHomeIds;
        Specification<DeviceEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (homeId != null) {
                predicates.add(cb.equal(root.get("home").get("id"), homeId));
            } else if (scopedHomeIds != null) {
                predicates.add(root.get("home").get("id").in(scopedHomeIds));
            }
            if (roomId != null) {
                predicates.add(cb.equal(root.get("room").get("id"), roomId));
            }
            if (deviceType != null) {
                predicates.add(cb.equal(root.get("deviceType"), deviceType));
            }
            if (connectionStatus != null) {
                predicates.add(cb.equal(root.get("connectionStatus"), connectionStatus));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("id")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("serialNumber")), pattern),
                        cb.like(cb.lower(root.get("modelCode")), pattern),
                        cb.like(cb.lower(root.get("tbDeviceName")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<DeviceEntity> page = deviceRepository.findAll(spec, pageable);
        if (page.isEmpty()) {
            return PageResponse.empty(pageable.getPageNumber(), pageable.getPageSize());
        }

        List<String> deviceIds = page.getContent().stream().map(DeviceEntity::getId).toList();
        Map<String, DeviceLatestStateEntity> latestStateMap = deviceLatestStateRepository.findByDeviceIdIn(deviceIds)
                .stream()
                .collect(Collectors.toMap(DeviceLatestStateEntity::getDeviceId, Function.identity()));

        List<DeviceResponse> items = page.getContent().stream()
                .map(device -> toResponse(device, latestStateMap.get(device.getId())))
                .toList();

        return PageResponse.of(items, page);
    }

    @Transactional(readOnly = true)
    public DeviceResponse getDevice(UserPrincipal currentUser, String deviceId) {
        DeviceEntity device = findDeviceOrThrow(deviceId);
        DeviceLatestStateEntity latestState = deviceLatestStateRepository.findById(device.getId()).orElse(null);
        return toResponse(device, latestState);
    }

    @Transactional
    public DeviceResponse updateDevice(UserPrincipal currentUser, String deviceId, UpdateDeviceRequest request) {
        DeviceEntity device = findDeviceOrThrow(deviceId);
        Long homeId = device.getHome().getId();

        device.setRoom(resolveRoomInHome(request.getRoomId(), homeId));
        device.setName(request.getName().trim());

        DeviceEntity updated = deviceRepository.saveAndFlush(device);
        deviceMetaCacheService.evict(updated.getTbDeviceId());
        DeviceLatestStateEntity latestState = deviceLatestStateRepository.findById(updated.getId()).orElse(null);
        return toResponse(updated, latestState);
    }

    @Transactional
    public DeviceResponse patchDevice(UserPrincipal currentUser, String deviceId, PatchDeviceRequest request) {
        DeviceEntity device = findDeviceOrThrow(deviceId);
        Long homeId = device.getHome().getId();

        if (Boolean.TRUE.equals(request.getClearRoom())) {
            device.setRoom(null);
        } else if (request.getRoomId() != null) {
            device.setRoom(resolveRoomInHome(request.getRoomId(), homeId));
        }

        if (request.getName() != null && !request.getName().isBlank()) {
            device.setName(request.getName().trim());
        }

        DeviceEntity updated = deviceRepository.saveAndFlush(device);
        deviceMetaCacheService.evict(updated.getTbDeviceId());
        DeviceLatestStateEntity latestState = deviceLatestStateRepository.findById(updated.getId()).orElse(null);
        return toResponse(updated, latestState);
    }

    @Transactional
    public void deleteDevice(UserPrincipal currentUser, String deviceId) {
        DeviceEntity device = findDeviceOrThrow(deviceId);
        deviceMetaCacheService.evict(device.getTbDeviceId());
        thingsboardGateway.deleteDeviceSafely(device.getTbDeviceId());
        deviceRepository.delete(device);
    }

    private DeviceEntity findDeviceOrThrow(String deviceId) {
        return deviceRepository.findById(deviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", "id", deviceId));
    }

    private RoomEntity resolveRoomInHome(Long roomId, Long homeId) {
        if (roomId == null) {
            return null;
        }
        RoomEntity room = roomRepository.findById(roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Room", "id", roomId));
        if (!room.getHome().getId().equals(homeId)) {
            throw new BadRequestException("device.error.room_not_in_home", roomId, homeId);
        }
        return room;
    }

    private DeviceResponse toResponse(DeviceEntity device, DeviceLatestStateEntity latestState) {
        RoomEntity room = device.getRoom();
        return DeviceResponse.builder()
                .id(device.getId())
                .homeId(device.getHome().getId())
                .roomId(room != null ? room.getId() : null)
                .roomName(room != null ? room.getName() : null)
                .name(device.getName())
                .tbDeviceId(device.getTbDeviceId())
                .tbDeviceName(device.getTbDeviceName())
                .serialNumber(device.getSerialNumber())
                .modelCode(device.getModelCode())
                .certSerialNumber(device.getCertSerialNumber())
                .deviceType(device.getDeviceType())
                .connectionStatus(device.getConnectionStatus())
                .clientAttributes(device.getClientAttributes() != null ? device.getClientAttributes() : Map.of())
                .latestTelemetry(latestState != null && latestState.getTelemetryJson() != null
                        ? latestState.getTelemetryJson()
                        : Map.of())
                .lastTelemetryTs(latestState != null ? latestState.getLastTelemetryTs() : null)
                .lastSeenAt(device.getLastSeenAt())
                .provisionedAt(device.getProvisionedAt())
                .createdAt(device.getCreatedAt())
                .updatedAt(device.getUpdatedAt())
                .build();
    }
}
