package vn.edu.hust.smarthome.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.RpcMethodSpec;
import vn.edu.hust.smarthome.dto.rpc.DeviceRpcSupportResponse;
import vn.edu.hust.smarthome.dto.rpc.RpcCommandRequest;
import vn.edu.hust.smarthome.dto.rpc.RpcCommandResponse;
import vn.edu.hust.smarthome.entity.ControlLogEntity;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.ControlStatus;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.exception.BadGatewayException;
import vn.edu.hust.smarthome.exception.ForbiddenException;
import vn.edu.hust.smarthome.exception.GatewayTimeoutException;
import vn.edu.hust.smarthome.repository.ControlLogRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.HomePermissionService;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbDeviceFirmwareSchema;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbRpcCommand;
import vn.edu.hust.smarthome.service.ThingsboardGateway.TbRpcResult;
import vn.edu.hust.smarthome.utils.RedisCacheResolver;
import vn.edu.hust.smarthome.utils.RpcCommandValidator;
import vn.edu.hust.smarthome.utils.RpcManifestParser;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceRpcService {

    private static final String CACHE_KEY_PREFIX = "rpc:schema:";
    private static final List<String> FW_CLIENT_ATTR_KEYS = List.of(
            "current_fw_version",
            "firmware_version",
            "current_fw_title"
    );

    private final DeviceRepository deviceRepository;
    private final UserRepository userRepository;
    private final ControlLogRepository controlLogRepository;
    private final HomePermissionService homePermissionService;
    private final ThingsboardGateway thingsboardGateway;
    private final RpcCommandValidator rpcCommandValidator;
    private final RedisCacheResolver redisCacheResolver;
    private final SmarthomeProperties properties;

    public DeviceRpcSupportResponse getSupportedRpc(String deviceId) {
        DeviceEntity device = findDeviceOrThrow(deviceId);
        return resolveRpcSupport(device);
    }

    public RpcCommandResponse sendRpcCommand(UserPrincipal currentUser, RpcCommandRequest request) {
        DeviceEntity device = findDeviceOrThrow(request.deviceId());
        DeviceRpcSupportResponse support = resolveRpcSupport(device);

        RpcManifest manifest = RpcManifestParser.parse(support.rpcSchema());

        log.info("Manifest file: {}", manifest.toString());

        RpcMethodSpec methodSpec = resolveMethodSpec(manifest, request.method());

        if (methodSpec.isInternal()) {
            throw new ForbiddenException("rpc.error.method_internal", request.method());
        }

        enforceMinRole(currentUser, device.getId(), methodSpec.minRole());

        Map<String, Object> params = Optional.ofNullable(request.params()).orElseGet(LinkedHashMap::new);
        rpcCommandValidator.validateParams(methodSpec, params);

        // Gửi lệnh điều khiển
        boolean twoWay = methodSpec.isMethodTwoway();
        int timeoutMs = properties.getThingsboard().getRpcTimeoutMs();

        TbRpcResult result = thingsboardGateway.sendDeviceRpc(
                new TbRpcCommand(device.getTbDeviceId(), methodSpec.method(), params, timeoutMs, twoWay)
        );

        ControlStatus status = resolveControlStatus(twoWay, methodSpec, result);
        Map<String, Object> responsePayloadToStore = resolveResponsePayloadToStore(result);

        // Ghi log
        UserEntity actor = userRepository.findById(currentUser.getId()).orElse(null);
        ControlLogEntity savedLog = controlLogRepository.save(ControlLogEntity.builder()
                .device(device)
                .user(actor)
                .rpcMethod(methodSpec.method())
                .requestParams(params)
                .responsePayload(responsePayloadToStore)
                .status(status)
                .latencyMs(result.latencyMs())
                .build());

        if (status == ControlStatus.TIMEOUT) {
            throw new GatewayTimeoutException("rpc.error.timeout", methodSpec.method(), device.getId());
        }
        if (status == ControlStatus.ERROR) {
            throw new BadGatewayException("rpc.error.upstream_failed", result.errorMessage());
        }

        return RpcCommandResponse.builder()
                .controlLogId(savedLog.getId())
                .deviceId(device.getId())
                .method(methodSpec.method())
                .status(status)
                .requestParams(params)
                .responsePayload(result.responsePayload() != null ? result.responsePayload() : Map.of())
                .latencyMs(result.latencyMs())
                .executedAt(savedLog.getCreatedAt())
                .build();
    }

    private DeviceRpcSupportResponse resolveRpcSupport(DeviceEntity device) {
        String cacheKey = CACHE_KEY_PREFIX + device.getId();
        DeviceRpcSupportResponse cached = redisCacheResolver.readCache(cacheKey, DeviceRpcSupportResponse.class);
        if (cached != null) {
            return cached;
        }

        String reportedVersion = extractFirstNonBlank(
                device.getClientAttributes(), "current_fw_version", "firmware_version"
        );
        String reportedTitle = extractFirstNonBlank(device.getClientAttributes(), "current_fw_title");

        if (reportedVersion == null && device.getTbDeviceId() != null && !device.getTbDeviceId().isBlank()) {
            try {
                Map<String, Object> clientAttrs = thingsboardGateway.getAttributesByScope(
                        device.getTbDeviceId(), "CLIENT_SCOPE", FW_CLIENT_ATTR_KEYS
                );
                reportedVersion = extractFirstNonBlank(clientAttrs, "current_fw_version", "firmware_version");
                if (reportedTitle == null) {
                    reportedTitle = extractFirstNonBlank(clientAttrs, "current_fw_title");
                }
            } catch (Exception ex) {
                log.debug("Failed to fetch CLIENT_SCOPE firmware attrs for tbDeviceId={}: {}",
                        device.getTbDeviceId(), ex.getMessage());
            }
        }

        SmarthomeProperties.Pki.ModelSpec modelSpec = device.getModelCode() != null
                ? properties.getPki().getAllowedModels().get(device.getModelCode())
                : null;
        String tbProfileType = modelSpec != null ? modelSpec.getTbProfileType() : "DEFAULT";

        TbDeviceFirmwareSchema schema = thingsboardGateway.getDeviceRpcSchema(
                device.getTbDeviceId(), tbProfileType, reportedVersion, reportedTitle
        );
        if (schema == null || schema.rpcSchema() == null || schema.rpcSchema().isEmpty()) {
            throw new ResourceNotFoundException("rpc.error.schema_not_found", device.getId());
        }

        DeviceRpcSupportResponse response = DeviceRpcSupportResponse.builder()
                .deviceId(device.getId())
                .modelCode(device.getModelCode())
                .otaPackageId(schema.otaPackageId())
                .firmwareTitle(schema.firmwareTitle())
                .firmwareVersion(schema.firmwareVersion())
                .manifestHash(schema.manifestHash())
                .rpcSchema(schema.rpcSchema())
                .build();

        long ttlSeconds = Math.max(30L, properties.getTelemetry().getAttributesCacheTtlSeconds());
        redisCacheResolver.writeCache(cacheKey, response, Duration.ofSeconds(ttlSeconds));
        return response;
    }

    private RpcMethodSpec resolveMethodSpec(RpcManifest manifest, String requestedMethod) {
        String target = requestedMethod != null ? requestedMethod.trim() : "";
        if (manifest == null || manifest.rpcMethods() == null) {
            throw new BadRequestException("rpc.error.method_not_supported", target);
        }
        return manifest.rpcMethods().stream()
                .filter(spec -> spec != null && matchesMethod(spec, target))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("rpc.error.method_not_supported", target));
    }

    private boolean matchesMethod(RpcMethodSpec spec, String target) {
        if (target.equals(spec.method())) {
            return true;
        }
        return spec.aliases() != null && spec.aliases().contains(target);
    }

    private void enforceMinRole(UserPrincipal currentUser, String deviceId, String minRole) {
        if (!"ADMIN".equalsIgnoreCase(minRole)) {
            return;
        }
        boolean isSysAdmin = currentUser != null && SystemRole.ROLE_ADMIN.equals(currentUser.getSystemRole());
        if (!isSysAdmin && !homePermissionService.canManageDevice(currentUser, deviceId)) {
            throw new ForbiddenException("error.access_denied");
        }
    }

    private ControlStatus resolveControlStatus(boolean twoWay, RpcMethodSpec spec, TbRpcResult result) {
        if (result.timedOut()) {
            return ControlStatus.TIMEOUT;
        }
        if (!result.success()) {
            return ControlStatus.ERROR;
        }
        if (twoWay
                && spec.responseSchema() != null
                && spec.responseSchema().successField() != null
                && !spec.responseSchema().successField().isBlank()
                && result.responsePayload() != null) {
            Object ok = result.responsePayload().get(spec.responseSchema().successField());
            if (Boolean.FALSE.equals(ok)) {
                return ControlStatus.REJECTED;
            }
        }
        return ControlStatus.APPLIED;
    }

    private Map<String, Object> resolveResponsePayloadToStore(TbRpcResult result) {
        if (result.responsePayload() != null && !result.responsePayload().isEmpty()) {
            return result.responsePayload();
        }
        if (result.errorMessage() != null && !result.errorMessage().isBlank()) {
            return Map.of("error", result.errorMessage());
        }
        return null;
    }

    private DeviceEntity findDeviceOrThrow(String deviceId) {
        return deviceRepository.findById(deviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", "id", deviceId));
    }

    private String extractFirstNonBlank(Map<String, Object> attrs, String... keys) {
        if (attrs == null || attrs.isEmpty()) {
            return null;
        }
        for (String key : keys) {
            Object val = attrs.get(key);
            if (val != null) {
                String text = String.valueOf(val).trim();
                if (!text.isEmpty() && !"null".equalsIgnoreCase(text)) {
                    return text;
                }
            }
        }
        return null;
    }
}
