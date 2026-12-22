package vn.edu.hust.smarthome.service.device;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.manifest.RpcManifest.IdentitySpec;
import vn.edu.hust.smarthome.dto.rpc.DeviceRpcSupportResponse;
import vn.edu.hust.smarthome.dto.rpc.RpcCommandRequest;
import vn.edu.hust.smarthome.dto.rpc.RpcCommandResponse;
import vn.edu.hust.smarthome.dto.rpc.RpcManifestDeleteResponse;
import vn.edu.hust.smarthome.dto.rpc.RpcManifestUpdateResponse;
import vn.edu.hust.smarthome.entity.ControlLogEntity;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.ControlStatus;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.exception.BadGatewayException;
import vn.edu.hust.smarthome.exception.ForbiddenException;
import vn.edu.hust.smarthome.exception.RequestTimeoutException;
import vn.edu.hust.smarthome.repository.ControlLogRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.HomePermissionService;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway.TbDeviceFirmwareSchema;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway.TbManifestDeleteCommand;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway.TbManifestDeleteResult;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway.TbManifestUpdateCommand;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway.TbManifestUpdateResult;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway.TbRpcCommand;
import vn.edu.hust.smarthome.service.thingsboard.ThingsboardGateway.TbRpcResult;
import vn.edu.hust.smarthome.utils.RedisCacheResolver;
import vn.edu.hust.smarthome.utils.RpcCommandValidator;
import vn.edu.hust.smarthome.utils.RpcManifestParser;
import vn.edu.hust.smarthome.utils.RpcManifestValidator;

import java.io.IOException;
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
    private final RpcManifestValidator rpcManifestValidator;
    private final RedisCacheResolver redisCacheResolver;
    private final SmarthomeProperties properties;

    public DeviceRpcSupportResponse getSupportedRpc(String deviceId) {
        DeviceEntity device = findDeviceOrThrow(deviceId);
        return resolveRpcSupport(device);
    }

    public RpcManifestUpdateResponse updateRpcManifest(
            MultipartFile rpcManifestFile,
            String otaPackageId,
            String tag,
            String releaseNotes
    ) {
        if (rpcManifestFile == null || rpcManifestFile.isEmpty()) {
            throw new BadRequestException("ota.error.manifest_file_required");
        }
        long maxManifestBytes = properties.getOta().getMaxManifestSizeBytes();
        if (rpcManifestFile.getSize() > maxManifestBytes) {
            throw new BadRequestException("ota.error.manifest_file_too_large", maxManifestBytes);
        }

        byte[] manifestBytes = readBytes(rpcManifestFile, "ota.error.manifest_file_required");
        RpcManifestValidator.ValidatedManifest validated = rpcManifestValidator.validateAndHash(manifestBytes);
        IdentitySpec identity = validated.manifest().identity();
        SmarthomeProperties.Pki.ModelSpec modelSpec =
                properties.getPki().getAllowedModels().get(identity.modelCode());

        String cleanOtaPackageId = normalizeOptional(otaPackageId);
        String cleanTag = normalizeOptional(tag);
        String cleanReleaseNotes = normalizeOptional(releaseNotes);

        TbManifestUpdateResult result = thingsboardGateway.updateOtaPackageManifest(
                new TbManifestUpdateCommand(
                        cleanOtaPackageId,
                        modelSpec.getTbProfileType(),
                        identity.modelCode(),
                        identity.firmwareTitle().trim(),
                        identity.firmwareVersion().trim(),
                        cleanTag,
                        cleanReleaseNotes,
                        validated.canonicalMap(),
                        validated.manifestHash()
                )
        );

        deleteFromCacheRpcSchemaByModelCode(identity.modelCode());

        return RpcManifestUpdateResponse.builder()
                .otaPackageId(result.otaPackageId())
                .deviceProfileId(result.deviceProfileId())
                .modelCode(identity.modelCode())
                .deviceType(modelSpec.getDeviceType())
                .firmwareTitle(result.title())
                .firmwareVersion(result.version())
                .manifestHash(validated.manifestHash())
                .tag(cleanTag != null ? cleanTag : result.tag())
                .releaseNotes(cleanReleaseNotes)
                .updatedAt(result.updatedAt())
                .build();
    }

    public RpcManifestDeleteResponse deleteRpcManifest(
            String otaPackageId,
            String modelCode,
            String firmwareTitle,
            String firmwareVersion
    ) {
        String cleanId = normalizeOptional(otaPackageId);
        String cleanModelCode = normalizeOptional(modelCode);
        String cleanTitle = normalizeOptional(firmwareTitle);
        String cleanVersion = normalizeOptional(firmwareVersion);

        if (cleanId == null && (cleanModelCode == null || cleanTitle == null || cleanVersion == null)) {
            throw new BadRequestException("ota.error.delete_target_required");
        }

        String tbProfileType = null;
        if (cleanModelCode != null) {
            SmarthomeProperties.Pki.ModelSpec modelSpec =
                    properties.getPki().getAllowedModels().get(cleanModelCode);
            if (modelSpec == null) {
                throw new BadRequestException("pki.error.unsupported_model_code", cleanModelCode);
            }
            tbProfileType = modelSpec.getTbProfileType();
        }

        TbManifestDeleteResult result = thingsboardGateway.deleteOtaPackageManifest(
                new TbManifestDeleteCommand(
                        cleanId,
                        tbProfileType,
                        cleanModelCode,
                        cleanTitle,
                        cleanVersion
                )
        );

        deleteFromCacheRpcSchemaByModelCode(result.modelCode());

        return RpcManifestDeleteResponse.builder()
                .otaPackageId(result.otaPackageId())
                .deviceProfileId(result.deviceProfileId())
                .modelCode(result.modelCode())
                .firmwareTitle(result.title())
                .firmwareVersion(result.version())
                .deletedKeys(result.deletedKeys())
                .deletedAt(result.deletedAt())
                .build();
    }

    public RpcCommandResponse sendRpcCommand(UserPrincipal currentUser, RpcCommandRequest request) {
        DeviceEntity device = findDeviceOrThrow(request.deviceId());
        DeviceRpcSupportResponse support = resolveRpcSupport(device);

        Map<String, Object> rpcSchema = RpcManifestParser.parseToMap(support.rpcSchema());
        if (rpcSchema == null || rpcSchema.isEmpty()) {
            throw new ResourceNotFoundException("rpc.error.schema_not_found", device.getId());
        }

        Map<String, Object> methodSpec = resolveMethodSpec(rpcSchema, request.method());
        String methodName = Optional.ofNullable(extractString(methodSpec, "method"))
                .orElse(request.method().trim());

        if ("internal".equalsIgnoreCase(extractString(methodSpec, "visibility"))) {
            throw new ForbiddenException("rpc.error.method_internal", request.method());
        }

        enforceMinRole(currentUser, device.getId(), extractString(methodSpec, "min_role"));

        Map<String, Object> params = Optional.ofNullable(request.params()).orElseGet(LinkedHashMap::new);
        rpcCommandValidator.validateParams(methodSpec, params);

        // Gửi lệnh điều khiển
        String direction = extractString(methodSpec, "direction");
        boolean twoWay = direction == null || "two_way".equalsIgnoreCase(direction);
        int timeoutMs = properties.getThingsboard().getRpcTimeoutMs();

        TbRpcResult result = thingsboardGateway.sendDeviceRpc(
                new TbRpcCommand(device.getTbDeviceId(), methodName, params, timeoutMs, twoWay)
        );

        ControlStatus status = resolveControlStatus(twoWay, methodSpec, result);
        Map<String, Object> responsePayloadToStore = resolveResponsePayloadToStore(result);

        // Ghi log
        UserEntity actor = userRepository.findById(currentUser.getId()).orElse(null);
        ControlLogEntity savedLog = controlLogRepository.save(ControlLogEntity.builder()
                .device(device)
                .user(actor)
                .rpcMethod(methodName)
                .requestParams(params)
                .responsePayload(responsePayloadToStore)
                .status(status)
                .latencyMs(result.latencyMs())
                .build());

        if (status == ControlStatus.TIMEOUT) {
            throw new RequestTimeoutException("rpc.error.timeout", methodName, device.getId());
        }
        if (status == ControlStatus.ERROR) {
            throw new BadGatewayException("rpc.error.upstream_failed", result.errorMessage());
        }

        return RpcCommandResponse.builder()
                .controlLogId(savedLog.getId())
                .deviceId(device.getId())
                .method(methodName)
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

    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveMethodSpec(Map<String, Object> rpcSchema, String requestedMethod) {
        String target = requestedMethod != null ? requestedMethod.trim() : "";
        if (rpcSchema == null || !(rpcSchema.get("rpc_methods") instanceof List<?> methods)) {
            throw new BadRequestException("rpc.error.method_not_supported", target);
        }
        return methods.stream()
                .filter(Map.class::isInstance)
                .map(entry -> (Map<String, Object>) entry)
                .filter(spec -> matchesMethod(spec, target))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("rpc.error.method_not_supported", target));
    }

    private boolean matchesMethod(Map<String, Object> spec, String target) {
        if (target.equals(extractString(spec, "method"))) {
            return true;
        }
        if (spec.get("aliases") instanceof List<?> aliases) {
            return aliases.stream().filter(String.class::isInstance).anyMatch(target::equals);
        }
        return false;
    }

    private static String extractString(Map<String, Object> map, String key) {
        if (map == null || key == null) {
            return null;
        }
        Object val = map.get(key);
        return val != null ? String.valueOf(val) : null;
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

    private ControlStatus resolveControlStatus(boolean twoWay, Map<String, Object> spec, TbRpcResult result) {
        if (result.timedOut()) {
            return ControlStatus.TIMEOUT;
        }
        if (!result.success()) {
            return ControlStatus.ERROR;
        }
        if (twoWay && result.responsePayload() != null && spec.get("response_schema") instanceof Map<?, ?> respSchema) {
            Object rawSuccessField = respSchema.get("success_field");
            String successField = rawSuccessField != null ? String.valueOf(rawSuccessField) : null;
            if (successField != null && !successField.isBlank()) {
                Object ok = result.responsePayload().get(successField);
                if (Boolean.FALSE.equals(ok)) {
                    return ControlStatus.REJECTED;
                }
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

    private void deleteFromCacheRpcSchemaByModelCode(String modelCode) {
        if (modelCode == null || modelCode.isBlank()) {
            return;
        }
        List<String> affectedDeviceIds = deviceRepository.findIdsByModelCode(modelCode);
        if (affectedDeviceIds != null && !affectedDeviceIds.isEmpty()) {
            List<String> cacheKeys = affectedDeviceIds.stream()
                    .map(id -> CACHE_KEY_PREFIX + id)
                    .toList();
            redisCacheResolver.deleteCaches(cacheKeys);
        }
    }

    private byte[] readBytes(MultipartFile file, String errorKey) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException(errorKey);
        }
    }

    private static String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
