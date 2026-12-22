package vn.edu.hust.smarthome.service.thingsboard;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.thingsboard.client.ApiException;
import org.thingsboard.client.api.ThingsboardApi;
import org.thingsboard.client.model.*;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.DuplicateResourceException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.exception.ThingsboardApiException;
import vn.edu.hust.smarthome.utils.RpcManifestParser;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ThingsboardService implements ThingsboardGateway {

    private static final String TOKEN_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final long FIXED_RPC_CALL_TIMEOUT_MS = 10_000L;
    private static final List<String> MANIFEST_ATTRIBUTE_KEYS = List.of(
            "rpc_schema",
            "manifest_hash",
            "manifest_updated_at"
    );
    private static final int MAX_OTA_PACKAGE_PAGES = 50;

    @FunctionalInterface
    private interface TbCallable<T> {
        T call() throws ApiException;
    }

    private final ThingsboardApi tbClient;
    private final RestClient tbRestClient;
    private final SmarthomeProperties properties;
    private final JsonMapper jsonMapper;
    private final ExecutorService tbCallExecutor;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public ThingsboardService(
            ThingsboardApi tbClient,
            @Qualifier("thingsboardRestClient") RestClient tbRestClient,
            SmarthomeProperties properties,
            JsonMapper jsonMapper
    ) {
        this(tbClient, tbRestClient, properties, jsonMapper, Executors.newVirtualThreadPerTaskExecutor());
    }

    ThingsboardService(
            ThingsboardApi tbClient,
            RestClient tbRestClient,
            SmarthomeProperties properties,
            JsonMapper jsonMapper,
            ExecutorService tbCallExecutor
    ) {
        this.tbClient = tbClient;
        this.tbRestClient = tbRestClient;
        this.properties = properties;
        this.jsonMapper = jsonMapper;
        this.tbCallExecutor = tbCallExecutor;
    }

    @PreDestroy
    void shutdownTbCallExecutor() {
        tbCallExecutor.shutdownNow();
    }

    @Override
    public TbProvisionResult provisionDevice(TbProvisionCommand command) {
        Device device = new Device();
        device.setName(command.serialNumber());
        device.setType(command.tbProfileType());
        device.setLabel(command.deviceName());

        Device created;
        try {
            created = tbClient.saveDevice(
                    ThingsboardApi.SaveDeviceArgs.builder()
                            .device(device)
                            .build()
            );
        } catch (ApiException ex) {
            throw new ThingsboardApiException("ThingsBoard saveDevice failed (HTTP " + ex.getCode() + ")", ex);
        }

        if (created == null || created.getId() == null) {
            throw new ThingsboardApiException("ThingsBoard API returned empty device ID");
        }

        String tbDeviceId = created.getId().getId().toString();

        try {
            Map<String, Object> serverAttrs = new LinkedHashMap<>();
            serverAttrs.put("homeId", command.homeId());
            serverAttrs.put("serialNumber", command.serialNumber());
            serverAttrs.put("modelCode", command.modelCode());
            serverAttrs.put("certSerialNumber", command.certSerialNumber());
            String attrsJson = jsonMapper.writeValueAsString(serverAttrs);

            tbClient.saveEntityAttributesV1(
                    ThingsboardApi.SaveEntityAttributesV1Args.builder()
                            .entityType("DEVICE")
                            .entityId(tbDeviceId)
                            .scope("SERVER_SCOPE")
                            .body(attrsJson)
                            .build()
            );

            DeviceCredentials creds = tbClient.getDeviceCredentialsByDeviceId(
                    ThingsboardApi.GetDeviceCredentialsByDeviceIdArgs.builder()
                            .deviceId(tbDeviceId)
                            .build()
            );
            if (creds == null || creds.getCredentialsId().isBlank()) {
                throw new ThingsboardApiException("ThingsBoard returned empty device credentials for " + tbDeviceId);
            }
            return new TbProvisionResult(tbDeviceId, created.getName(), creds.getCredentialsId());
        } catch (Exception ex) {
            deleteDeviceSafely(tbDeviceId);
            throw (RuntimeException) ex;
        }
    }

    @Override
    public String rotateAccessToken(String tbDeviceId) {
        try {
            DeviceCredentials creds = tbClient.getDeviceCredentialsByDeviceId(
                    ThingsboardApi.GetDeviceCredentialsByDeviceIdArgs.builder()
                            .deviceId(tbDeviceId)
                            .build()
            );
            if (creds == null) {
                throw new ThingsboardApiException("ThingsBoard credentials not found for device " + tbDeviceId);
            }
            String newToken = generateToken(24);
            creds.setCredentialsType(DeviceCredentialsType.ACCESS_TOKEN);
            creds.setCredentialsId(newToken);
            creds.setCredentialsValue(null);

            tbClient.updateDeviceCredentials(
                    ThingsboardApi.UpdateDeviceCredentialsArgs.builder()
                            .deviceCredentials(creds)
                            .build()
            );
            return newToken;
        } catch (ApiException ex) {
            throw new ThingsboardApiException("ThingsBoard updateDeviceCredentials failed (HTTP " + ex.getCode() + ")", ex);
        }
    }

    @Override
    public void deleteDeviceSafely(String tbDeviceId) {
        if (tbDeviceId == null || tbDeviceId.isBlank()) {
            return;
        }
        try {
            tbClient.deleteDevice(
                    ThingsboardApi.DeleteDeviceArgs.builder()
                            .deviceId(tbDeviceId)
                            .build()
            );
        } catch (ApiException ex) {
            if (ex.getCode() == 404) {
                log.debug("ThingsBoard device {} already absent during cleanup", tbDeviceId);
                return;
            }
            log.warn("Failed to delete ThingsBoard device {} (HTTP {}): {}", tbDeviceId, ex.getCode(), ex.getMessage());
        } catch (Exception ex) {
            log.warn("Unexpected error deleting ThingsBoard device {}: {}", tbDeviceId, ex.getMessage());
        }
    }

    @Override
    public Map<String, List<TbTimeseriesPoint>> getTimeseriesHistory(
            String tbDeviceId,
            List<String> keys,
            Instant startTs,
            Instant endTs,
            Long intervalMs,
            String agg,
            Integer limit
    ) {
        try {
            String normalizedAgg = (agg == null || agg.isBlank()) ? "NONE" : agg.trim().toUpperCase();
            ThingsboardApi.GetTimeseriesHistoryArgs.Builder builder =
                    ThingsboardApi.GetTimeseriesHistoryArgs.builder()
                            .entityType("DEVICE")
                            .entityId(tbDeviceId)
                            .startTs(startTs.toEpochMilli())
                            .endTs(endTs.toEpochMilli())
                            .agg(normalizedAgg)
                            .orderBy("ASC")
                            .useStrictDataTypes(true);

            if (keys != null && !keys.isEmpty()) {
                builder.keys(String.join(",", keys));
            }
            if (intervalMs != null && intervalMs > 0 && !"NONE".equals(normalizedAgg)) {
                builder.interval(intervalMs);
            }
            if (limit != null && limit > 0 && "NONE".equals(normalizedAgg)) {
                builder.limit(String.valueOf(limit));
            }

            Map<String, List<TsData>> raw = tbClient.getTimeseriesHistory(builder.build());
            Map<String, List<TbTimeseriesPoint>> result = new LinkedHashMap<>();
            if (raw == null) {
                return result;
            }
            for (Map.Entry<String, List<TsData>> entry : raw.entrySet()) {
                List<TbTimeseriesPoint> points = new ArrayList<>();
                if (entry.getValue() != null) {
                    for (TsData data : entry.getValue()) {
                        Instant ts = data.getTs() != null ? Instant.ofEpochMilli(data.getTs()) : null;
                        points.add(new TbTimeseriesPoint(ts, data.getValue()));
                    }
                }
                result.put(entry.getKey(), points);
            }
            return result;
        } catch (ApiException ex) {
            throw new ThingsboardApiException("ThingsBoard getTimeseriesHistory failed (HTTP " + ex.getCode() + ")", ex);
        }
    }

    @Override
    public Map<String, TbTimeseriesPoint> getLatestTimeseries(String tbDeviceId, List<String> keys) {
        try {
            ThingsboardApi.GetLatestTimeseriesArgs.Builder builder =
                    ThingsboardApi.GetLatestTimeseriesArgs.builder()
                            .entityType("DEVICE")
                            .entityId(tbDeviceId)
                            .useStrictDataTypes(true);
            if (keys != null && !keys.isEmpty()) {
                builder.keys(String.join(",", keys));
            }

            Map<String, List<TsData>> raw = tbClient.getLatestTimeseries(builder.build());
            Map<String, TbTimeseriesPoint> result = new LinkedHashMap<>();
            if (raw == null) {
                return result;
            }
            for (Map.Entry<String, List<TsData>> entry : raw.entrySet()) {
                List<TsData> values = entry.getValue();
                if (values != null && !values.isEmpty()) {
                    TsData latest = values.getFirst();
                    Instant ts = latest.getTs() != null ? Instant.ofEpochMilli(latest.getTs()) : null;
                    result.put(entry.getKey(), new TbTimeseriesPoint(ts, latest.getValue()));
                }
            }
            return result;
        } catch (ApiException ex) {
            throw new ThingsboardApiException("ThingsBoard getLatestTimeseries failed (HTTP " + ex.getCode() + ")", ex);
        }
    }

    @Override
    public Map<String, Object> getAttributesByScope(String tbDeviceId, String scope, List<String> keys) {
        try {
            ThingsboardApi.GetAttributesByScopeArgs.Builder builder =
                    ThingsboardApi.GetAttributesByScopeArgs.builder()
                            .entityType("DEVICE")
                            .entityId(tbDeviceId)
                            .scope(scope);
            if (keys != null && !keys.isEmpty()) {
                builder.keys(String.join(",", keys));
            }

            List<AttributeData> raw = tbClient.getAttributesByScope(builder.build());
            Map<String, Object> result = new LinkedHashMap<>();
            if (raw == null) {
                return result;
            }
            for (AttributeData attr : raw) {
                if (attr.getKey() != null) {
                    result.put(attr.getKey(), attr.getValue());
                }
            }
            return result;
        } catch (ApiException ex) {
            throw new ThingsboardApiException("ThingsBoard getAttributesByScope failed (HTTP " + ex.getCode() + ")", ex);
        }
    }

    @Override
    public TbOtaUploadResult uploadOtaPackage(TbOtaUploadCommand command) {
        DeviceProfileInfo profile = resolveDeviceProfile(command.tbProfileType());
        String deviceProfileId = profile.getId().getId().toString();

        // Lưu ota package đến thingsboard
        SaveOtaPackageInfoRequest infoRequest = new SaveOtaPackageInfoRequest()
                .deviceProfileId(profile.getId())
                .type(OtaPackageType.FIRMWARE)
                .title(command.title())
                .version(command.version());

        OtaPackageInfo created;
        try {
            created = tbClient.saveOtaPackageInfo(
                    ThingsboardApi.SaveOtaPackageInfoArgs.builder()
                            .saveOtaPackageInfoRequest(infoRequest)
                            .build()
            );
        } catch (ApiException ex) {
            if (isDuplicateOtaError(ex)) {
                throw new DuplicateResourceException("ota.error.package_already_exists", command.title(), command.version());
            }
            throw new ThingsboardApiException("ThingsBoard saveOtaPackageInfo failed (HTTP " + ex.getCode() + ")", ex);
        }

        if (created == null || created.getId() == null) {
            throw new ThingsboardApiException("ThingsBoard API returned empty OTA package ID");
        }

        String otaPackageId = created.getId().getId().toString();
        Path tempDir = null;
        Path tempFile = null;
        try {
            tempDir = Files.createTempDirectory("smarthome-ota-");
            tempFile = tempDir.resolve(command.fileName());
            Files.write(tempFile, command.firmwareBytes());

            OtaPackageInfo uploaded = tbClient.saveOtaPackageData(
                    ThingsboardApi.SaveOtaPackageDataArgs.builder()
                            .otaPackageId(otaPackageId)
                            .checksumAlgorithm("SHA256")
                            .checksum(command.checksumSha256())
                            ._file(tempFile.toFile())
                            .build()
            );

            // Đặt vào server attribute
            Map<String, Object> serverAttrs = new LinkedHashMap<>();
            serverAttrs.put("rpc_schema", command.rpcSchema());
            serverAttrs.put("manifest_hash", command.manifestHash());
            serverAttrs.put("model_code", command.modelCode());
            serverAttrs.put("firmware_version", command.version());
            serverAttrs.put("uploaded_at", Instant.now().toString());
            if (command.tag() != null && !command.tag().isBlank()) {
                serverAttrs.put("release_tag", command.tag());
            }
            if (command.releaseNotes() != null && !command.releaseNotes().isBlank()) {
                serverAttrs.put("release_notes", command.releaseNotes());
            }

            tbClient.saveEntityAttributesV1(
                    ThingsboardApi.SaveEntityAttributesV1Args.builder()
                            .entityType("OTA_PACKAGE")
                            .entityId(otaPackageId)
                            .scope("SERVER_SCOPE")
                            .body(jsonMapper.writeValueAsString(serverAttrs))
                            .build()
            );

            OtaPackageInfo finalInfo = uploaded != null ? uploaded : created;
            long dataSize = finalInfo.getDataSize() != null ? finalInfo.getDataSize() : command.firmwareBytes().length;
            String checksumAlg = finalInfo.getChecksumAlgorithm() != null
                    ? finalInfo.getChecksumAlgorithm().name()
                    : "SHA256";
            String checksum = finalInfo.getChecksum() != null && !finalInfo.getChecksum().isBlank()
                    ? finalInfo.getChecksum()
                    : command.checksumSha256();
            Instant createdAt = finalInfo.getCreatedTime() != null
                    ? Instant.ofEpochMilli(finalInfo.getCreatedTime())
                    : Instant.now();

            return new TbOtaUploadResult(
                    otaPackageId,
                    deviceProfileId,
                    finalInfo.getTitle() != null ? finalInfo.getTitle() : command.title(),
                    finalInfo.getVersion() != null ? finalInfo.getVersion() : command.version(),
                    finalInfo.getTag(),
                    finalInfo.getFileName() != null ? finalInfo.getFileName() : command.fileName(),
                    dataSize,
                    checksumAlg,
                    checksum,
                    createdAt
            );
        } catch (ApiException ex) {
            deleteOtaPackageSafely(otaPackageId);
            throw new ThingsboardApiException("ThingsBoard OTA upload failed (HTTP " + ex.getCode() + "): " + ex.getMessage(), ex);
        } catch (IOException ex) {
            deleteOtaPackageSafely(otaPackageId);
            throw new ThingsboardApiException("Failed to stage temporary OTA firmware file", ex);
        } catch (RuntimeException ex) {
            deleteOtaPackageSafely(otaPackageId);
            throw ex;
        } finally {
            cleanupTempFile(tempFile, tempDir);
        }
    }

    @Override
    public TbManifestUpdateResult updateOtaPackageManifest(TbManifestUpdateCommand command) {
        DeviceProfileInfo expectedProfile = resolveDeviceProfile(command.tbProfileType());
        String expectedProfileId = expectedProfile.getId().getId().toString();

        OtaPackageInfo target;
        if (command.otaPackageId() != null && !command.otaPackageId().isBlank()) {
            String pkgId = parseOtaPackageUuid(command.otaPackageId());
            target = executeNullableOnNotFound("getOtaPackageInfoById", () ->
                    tbClient.getOtaPackageInfoById(
                            ThingsboardApi.GetOtaPackageInfoByIdArgs.builder()
                                    .otaPackageId(pkgId)
                                    .build()
                    )
            );
            if (target == null || target.getId() == null) {
                throw new ResourceNotFoundException("ota.error.package_not_found_by_id", pkgId);
            }
            if (target.getType() != OtaPackageType.FIRMWARE) {
                throw new BadRequestException("ota.error.invalid_package_type", pkgId);
            }
            verifyPackageIdentity(pkgId, target, expectedProfileId, command.title(), command.version());
        } else {
            target = findExactOtaPackage(expectedProfileId, command.title(), command.version());
            if (target == null || target.getId() == null) {
                throw new ResourceNotFoundException(
                        "ota.error.package_not_found",
                        new Object[]{command.title(), command.version()}
                );
            }
        }

        String otaPackageId = target.getId().getId().toString();
        String deviceProfileId = target.getDeviceProfileId() != null && target.getDeviceProfileId().getId() != null
                ? target.getDeviceProfileId().getId().toString()
                : expectedProfileId;

        Instant updatedAt = Instant.now();
        Map<String, Object> serverAttrs = new LinkedHashMap<>();
        serverAttrs.put("rpc_schema", command.rpcSchema());
        serverAttrs.put("manifest_hash", command.manifestHash());
        serverAttrs.put("model_code", command.modelCode());
        serverAttrs.put("firmware_version", command.version());
        serverAttrs.put("manifest_updated_at", updatedAt.toString());
        if (command.tag() != null && !command.tag().isBlank()) {
            serverAttrs.put("release_tag", command.tag());
        }
        if (command.releaseNotes() != null && !command.releaseNotes().isBlank()) {
            serverAttrs.put("release_notes", command.releaseNotes());
        }

        String attrsJson = jsonMapper.writeValueAsString(serverAttrs);
        executeWithTimeout("saveEntityAttributesV1", standardTimeoutMs(), () ->
                tbClient.saveEntityAttributesV1(
                        ThingsboardApi.SaveEntityAttributesV1Args.builder()
                                .entityType("OTA_PACKAGE")
                                .entityId(otaPackageId)
                                .scope("SERVER_SCOPE")
                                .body(attrsJson)
                                .build()
                )
        );

        return new TbManifestUpdateResult(
                otaPackageId,
                deviceProfileId,
                target.getTitle() != null ? target.getTitle() : command.title(),
                target.getVersion() != null ? target.getVersion() : command.version(),
                target.getTag(),
                updatedAt
        );
    }

    @Override
    public TbManifestDeleteResult deleteOtaPackageManifest(TbManifestDeleteCommand command) {
        OtaPackageInfo target;
        String fallbackProfileId = null;

        if (command.otaPackageId() != null && !command.otaPackageId().isBlank()) {
            String pkgId = parseOtaPackageUuid(command.otaPackageId());
            target = executeNullableOnNotFound("getOtaPackageInfoById", () ->
                    tbClient.getOtaPackageInfoById(
                            ThingsboardApi.GetOtaPackageInfoByIdArgs.builder()
                                    .otaPackageId(pkgId)
                                    .build()
                    )
            );
            if (target == null || target.getId() == null) {
                throw new ResourceNotFoundException("ota.error.package_not_found_by_id", pkgId);
            }
            if (target.getType() != OtaPackageType.FIRMWARE) {
                throw new BadRequestException("ota.error.invalid_package_type", pkgId);
            }
            String expectedProfileId = null;
            if (command.tbProfileType() != null && !command.tbProfileType().isBlank()) {
                DeviceProfileInfo expectedProfile = resolveDeviceProfile(command.tbProfileType());
                expectedProfileId = expectedProfile.getId().getId().toString();
                fallbackProfileId = expectedProfileId;
            }
            verifyPackageIdentity(pkgId, target, expectedProfileId, command.title(), command.version());
        } else {
            DeviceProfileInfo profile = resolveDeviceProfile(command.tbProfileType());
            fallbackProfileId = profile.getId().getId().toString();
            target = findExactOtaPackage(fallbackProfileId, command.title(), command.version());
            if (target == null || target.getId() == null) {
                throw new ResourceNotFoundException(
                        "ota.error.package_not_found",
                        new Object[]{command.title(), command.version()}
                );
            }
        }

        String otaPackageId = target.getId().getId().toString();
        String deviceProfileId = target.getDeviceProfileId() != null && target.getDeviceProfileId().getId() != null
                ? target.getDeviceProfileId().getId().toString()
                : fallbackProfileId;

        Map<String, Object> attrMap = Optional.ofNullable(
                        executeNullableOnNotFound("getAttributesByScope(OTA_PACKAGE)", () ->
                                tbClient.getAttributesByScope(
                                        ThingsboardApi.GetAttributesByScopeArgs.builder()
                                                .entityType("OTA_PACKAGE")
                                                .entityId(otaPackageId)
                                                .scope("SERVER_SCOPE")
                                                .keys("rpc_schema,manifest_hash,model_code")
                                                .build()
                                )
                        )
                )
                .stream()
                .flatMap(List::stream)
                .filter(attr -> attr.getKey() != null && attr.getValue() != null)
                .collect(Collectors.toMap(
                        AttributeData::getKey,
                        AttributeData::getValue,
                        (existing, replacement) -> replacement,
                        LinkedHashMap::new
                ));

        if (!attrMap.containsKey("rpc_schema") || attrMap.get("rpc_schema") == null) {
            throw new ResourceNotFoundException("ota.error.manifest_not_found", otaPackageId);
        }

        String resolvedModelCode = resolveModelCode(command.modelCode(), attrMap);

        String keysToDelete = String.join(",", MANIFEST_ATTRIBUTE_KEYS);
        executeWithTimeout("deleteEntityAttributes", standardTimeoutMs(), () ->
                tbClient.deleteEntityAttributes(
                        ThingsboardApi.DeleteEntityAttributesArgs.builder()
                                .entityType("OTA_PACKAGE")
                                .entityId(otaPackageId)
                                .scope("SERVER_SCOPE")
                                .keys(keysToDelete)
                                .build()
                )
        );

        return new TbManifestDeleteResult(
                otaPackageId,
                deviceProfileId,
                resolvedModelCode,
                target.getTitle(),
                target.getVersion(),
                MANIFEST_ATTRIBUTE_KEYS,
                Instant.now()
        );
    }

    @Override
    public TbRpcResult sendDeviceRpc(TbRpcCommand command) {
        long startNanos = System.nanoTime();
        long rpcTimeoutMs = properties.getThingsboard().getRpcTimeoutMs();
        long callTimeoutMs = properties.getThingsboard().getCallTimeoutMs();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("method", command.method());
        body.put("params", Optional.ofNullable(command.params()).orElse(new LinkedHashMap<>()));
        body.put("timeout", rpcTimeoutMs);

        String payload = jsonMapper.writeValueAsString(body);
        String operation = command.twoWay() ? "handleTwoWayDeviceRPCRequestV2" : "handleOneWayDeviceRPCRequestV2";
        String path = command.twoWay() ? "/api/rpc/twoway/{deviceId}" : "/api/rpc/oneway/{deviceId}";

        try {
            String rawResponse = executeWithTimeout(operation, callTimeoutMs, () ->
                    sendRpcViaRestClient(operation, path, command.tbDeviceId(), payload)
            );
            int latencyMs = elapsedMillis(startNanos);
            return new TbRpcResult(true, parseRpcResponse(rawResponse), latencyMs, null, false);
        } catch (ThingsboardApiException ex) {
            int latencyMs = elapsedMillis(startNanos);
            return new TbRpcResult(false, Map.of(), latencyMs, ex.getMessage(), ex.isTimedOut());
        }
    }

    private String sendRpcViaRestClient(String operation, String path, String tbDeviceId, String payload) {
        try {
            return tbRestClient.post()
                    .uri(path, tbDeviceId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException ex) {
            int statusCode = ex.getStatusCode().value();
            String responseBody = ex.getResponseBodyAsString();
            String detail = !responseBody.isBlank() ? responseBody : ex.getMessage();
            boolean timedOut = isRpcTimeoutError(statusCode, responseBody, ex.getMessage(), ex.getCause());
            throw new ThingsboardApiException(
                    "ThingsBoard " + operation + " failed (HTTP " + statusCode + "): " + detail,
                    statusCode,
                    timedOut,
                    ex
            );
        } catch (ResourceAccessException ex) {
            boolean timedOut = isRpcTimeoutError(0, null, ex.getMessage(), ex.getCause());
            throw new ThingsboardApiException(
                    "ThingsBoard " + operation + " failed: " + ex.getMessage(),
                    timedOut ? 504 : null,
                    timedOut,
                    ex
            );
        }
    }

    private static boolean isRpcTimeoutError(int statusCode, String body, String msg, Throwable cause) {
        if (statusCode == 408 || statusCode == 504) {
            return true;
        }
        if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
            return true;
        }
        String combined = ((body != null ? body : "") + " " + (msg != null ? msg : "")).toLowerCase(Locale.ROOT);
        return combined.contains("timeout") || combined.contains("timed out");
    }

    @Override
    public TbDeviceFirmwareSchema getDeviceRpcSchema(
            String tbDeviceId,
            String tbProfileType,
            String reportedVersion,
            String reportedTitle
    ) {
        Device tbDevice = Optional.ofNullable(tbDeviceId)
                .filter(id -> !id.isBlank())
                .map(id -> executeNullableOnNotFound("getDeviceById", () ->
                        tbClient.getDeviceById(
                                ThingsboardApi.GetDeviceByIdArgs.builder()
                                        .deviceId(id)
                                        .build()
                        )
                ))
                .orElse(null);

        if (tbDevice == null) {
            return null;
        }

        Optional<String> assignedFirmwareId = Optional.ofNullable(tbDevice.getFirmwareId())
                .map(EntityId::getId)
                .map(Object::toString);

        Optional<OtaPackageInfo> matchedOta = assignedFirmwareId.isPresent()
                ? Optional.empty()
                : Optional.ofNullable(reportedVersion)
                .filter(version -> !version.isBlank())
                .map(version -> Optional.ofNullable(tbDevice.getDeviceProfileId())
                        .map(EntityId::getId)
                        .map(Object::toString)
                        .orElseGet(() -> Optional.ofNullable(resolveDeviceProfile(tbProfileType))
                                .map(DeviceProfileInfo::getId)
                                .map(EntityId::getId)
                                .map(Object::toString)
                                .orElse(null)))
                .filter(profileId -> !profileId.isBlank())
                .map(profileId -> findMatchingOtaPackage(profileId, reportedVersion, reportedTitle))
                .filter(pkg -> pkg.getId() != null);

        String otaPackageId = assignedFirmwareId
                .or(() -> matchedOta.map(pkg -> pkg.getId().getId().toString()))
                .orElse(null);

        if (otaPackageId == null) {
            return null;
        }

        String firmwareTitle = matchedOta.map(OtaPackageInfo::getTitle).orElse(null);
        String firmwareVersion = matchedOta.map(OtaPackageInfo::getVersion).orElse(null);

        Map<String, Object> attrMap = Optional.ofNullable(
                        executeNullableOnNotFound("getAttributesByScope(OTA_PACKAGE)", () ->
                                tbClient.getAttributesByScope(
                                        ThingsboardApi.GetAttributesByScopeArgs.builder()
                                                .entityType("OTA_PACKAGE")
                                                .entityId(otaPackageId)
                                                .scope("SERVER_SCOPE")
                                                .keys("rpc_schema,manifest_hash,firmware_version")
                                                .build()
                                )
                        )
                )
                .stream()
                .flatMap(List::stream)
                .filter(attr -> attr.getKey() != null && attr.getValue() != null)
                .collect(Collectors.toMap(
                        AttributeData::getKey,
                        AttributeData::getValue,
                        (existing, replacement) -> replacement,
                        LinkedHashMap::new
                ));

        if (attrMap.isEmpty()) {
            return null;
        }

        return Optional.ofNullable(attrMap.get("rpc_schema"))
                .map(RpcManifestParser::parseToMap)
                .filter(schemaMap -> !schemaMap.isEmpty())
                .map(schemaMap -> {
                    @SuppressWarnings("unchecked")
                    Optional<Map<?, ?>> identity = Optional.ofNullable(schemaMap.get("identity"))
                            .filter(Map.class::isInstance)
                            .map(Map.class::cast);

                    String manifestHash = Optional.ofNullable(attrMap.get("manifest_hash"))
                            .map(String::valueOf)
                            .orElse(null);

                    String resolvedTitle = Optional.ofNullable(firmwareTitle)
                            .or(() -> identity.map(id -> id.get("firmware_title")).map(String::valueOf))
                            .orElse(null);

                    String resolvedVersion = Optional.ofNullable(firmwareVersion)
                            .or(() -> Optional.ofNullable(attrMap.get("firmware_version")).map(String::valueOf))
                            .or(() -> identity.map(id -> id.get("firmware_version")).map(String::valueOf))
                            .orElse(null);

                    return new TbDeviceFirmwareSchema(
                            otaPackageId,
                            resolvedTitle,
                            resolvedVersion,
                            manifestHash,
                            schemaMap
                    );
                })
                .orElse(null);
    }

    private OtaPackageInfo findMatchingOtaPackage(String deviceProfileId, String reportedVersion, String reportedTitle) {
        PageDataOtaPackageInfo page = executeWithTimeout(
                "getOtaPackagesByDeviceProfileAndType",
                standardTimeoutMs(),
                () -> tbClient.getOtaPackagesByDeviceProfileAndType(
                        ThingsboardApi.GetOtaPackagesByDeviceProfileAndTypeArgs.builder()
                                .deviceProfileId(deviceProfileId)
                                .type("FIRMWARE")
                                .pageSize(100)
                                .page(0)
                                .sortProperty("createdTime")
                                .sortOrder("DESC")
                                .build()
                )
        );
        List<OtaPackageInfo> packages = (page != null && page.getData() != null)
                ? page.getData()
                : Collections.emptyList();
        String targetVersion = reportedVersion.trim();
        String targetTitle = (reportedTitle != null && !reportedTitle.isBlank()) ? reportedTitle.trim() : null;

        if (targetTitle != null) {
            Optional<OtaPackageInfo> exactMatch = packages.stream()
                    .filter(pkg -> targetVersion.equals(pkg.getVersion()) && targetTitle.equals(pkg.getTitle()))
                    .findFirst();
            if (exactMatch.isPresent()) {
                return exactMatch.get();
            }
        }
        return packages.stream()
                .filter(pkg -> targetVersion.equals(pkg.getVersion()))
                .findFirst()
                .orElse(null);
    }

    private OtaPackageInfo findExactOtaPackage(String deviceProfileId, String title, String version) {
        String targetTitle = title.trim();
        String targetVersion = version.trim();
        for (int page = 0; page < MAX_OTA_PACKAGE_PAGES; page++) {
            final int currentPage = page;
            PageDataOtaPackageInfo pageData = executeWithTimeout(
                    "getOtaPackagesByDeviceProfileAndType",
                    standardTimeoutMs(),
                    () -> tbClient.getOtaPackagesByDeviceProfileAndType(
                            ThingsboardApi.GetOtaPackagesByDeviceProfileAndTypeArgs.builder()
                                    .deviceProfileId(deviceProfileId)
                                    .type("FIRMWARE")
                                    .pageSize(100)
                                    .page(currentPage)
                                    .textSearch(targetTitle)
                                    .sortProperty("createdTime")
                                    .sortOrder("DESC")
                                    .build()
                    )
            );
            List<OtaPackageInfo> packages = (pageData != null && pageData.getData() != null)
                    ? pageData.getData()
                    : Collections.emptyList();
            for (OtaPackageInfo pkg : packages) {
                if (targetTitle.equals(pkg.getTitle()) && targetVersion.equals(pkg.getVersion())) {
                    return pkg;
                }
            }
            if (pageData == null || !Boolean.TRUE.equals(pageData.getHasNext())) {
                break;
            }
        }
        return null;
    }

    private String parseOtaPackageUuid(String rawId) {
        String trimmed = rawId.trim();
        try {
            return UUID.fromString(trimmed).toString();
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("ota.error.invalid_package_id", trimmed);
        }
    }

    private void verifyPackageIdentity(
            String pkgId,
            OtaPackageInfo target,
            String expectedProfileId,
            String expectedTitle,
            String expectedVersion
    ) {
        if (expectedProfileId != null && !expectedProfileId.isBlank()) {
            String actualProfileId = target.getDeviceProfileId() != null && target.getDeviceProfileId().getId() != null
                    ? target.getDeviceProfileId().getId().toString()
                    : null;
            if (!expectedProfileId.equals(actualProfileId)) {
                throw new BadRequestException(
                        "ota.error.manifest_identity_mismatch",
                        pkgId,
                        "device_profile_id expected " + expectedProfileId + " but got " + actualProfileId
                );
            }
        }
        if (expectedTitle != null && !expectedTitle.isBlank() && !expectedTitle.equals(target.getTitle())) {
            throw new BadRequestException(
                    "ota.error.manifest_identity_mismatch",
                    pkgId,
                    "title expected '" + expectedTitle + "' but got '" + target.getTitle() + "'"
            );
        }
        if (expectedVersion != null && !expectedVersion.isBlank() && !expectedVersion.equals(target.getVersion())) {
            throw new BadRequestException(
                    "ota.error.manifest_identity_mismatch",
                    pkgId,
                    "version expected '" + expectedVersion + "' but got '" + target.getVersion() + "'"
            );
        }
    }

    private String resolveModelCode(String requestedModelCode, Map<String, Object> attrMap) {
        if (requestedModelCode != null && !requestedModelCode.isBlank()) {
            return requestedModelCode;
        }
        Object attrModelCode = attrMap.get("model_code");
        if (attrModelCode != null) {
            String text = String.valueOf(attrModelCode).trim();
            if (!text.isEmpty() && !"null".equalsIgnoreCase(text)) {
                return text;
            }
        }
        Map<String, Object> schemaMap = RpcManifestParser.parseToMap(attrMap.get("rpc_schema"));
        if (schemaMap != null && schemaMap.get("identity") instanceof Map<?, ?> identity) {
            Object raw = identity.get("model_code");
            if (raw != null) {
                String text = String.valueOf(raw).trim();
                if (!text.isEmpty() && !"null".equalsIgnoreCase(text)) {
                    return text;
                }
            }
        }
        return null;
    }

    private <T> T executeWithTimeout(String operation, long timeoutMs, TbCallable<T> callable) {
        return executeWithCustomError(
                operation,
                timeoutMs,
                callable,
                ex -> defaultApiException(operation, ex)
        );
    }

    private <T> T executeNullableOnNotFound(String operation, TbCallable<T> callable) {
        try {
            return executeWithTimeout(operation, standardTimeoutMs(), callable);
        } catch (ThingsboardApiException ex) {
            if (isNotFoundError(ex)) {
                return null;
            }
            throw ex;
        }
    }

    private <T> T executeWithCustomError(
            String operation,
            long timeoutMs,
            TbCallable<T> callable,
            Function<ApiException, RuntimeException> apiErrorMapper
    ) {
        Future<T> future = tbCallExecutor.submit(callable::call);
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            future.cancel(true);
            throw new ThingsboardApiException(
                    "ThingsBoard " + operation + " timed out after " + timeoutMs + "ms", 504, true, ex
            );
        } catch (InterruptedException ex) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new ThingsboardApiException("ThingsBoard " + operation + " was interrupted", ex);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof ApiException apiEx) {
                throw apiErrorMapper.apply(apiEx);
            }
            if (cause instanceof RuntimeException runtimeEx) {
                throw runtimeEx;
            }
            throw new ThingsboardApiException("ThingsBoard " + operation + " failed unexpectedly", cause);
        }
    }

    private long standardTimeoutMs() {
        return Math.max(500L, properties.getThingsboard().getCallTimeoutMs());
    }


    private ThingsboardApiException defaultApiException(String operation, ApiException ex) {
        return new ThingsboardApiException(
                "ThingsBoard " + operation + " failed (HTTP " + ex.getCode() + "): " + ex.getMessage(),
                ex.getCode(),
                isRpcTimeoutError(ex),
                ex
        );
    }

    private static boolean isNotFoundError(ThingsboardApiException ex) {
        return Integer.valueOf(404).equals(ex.getStatusCode())
                || (ex.getCause() instanceof ApiException apiEx && apiEx.getCode() == 404);
    }

    private Map<String, Object> parseRpcResponse(String rawResponse) {
        if (rawResponse == null || rawResponse.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> parsed = jsonMapper.readValue(
                    rawResponse,
                    new TypeReference<>() {
                    }
            );
            return parsed != null ? parsed : Map.of();
        } catch (Exception ex) {
            return Map.of("raw", rawResponse);
        }
    }

    private static int elapsedMillis(long startNanos) {
        return (int) Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
    }

    private static boolean isRpcTimeoutError(ApiException ex) {
        if (ex.getCode() == 408 || ex.getCode() == 504) {
            return true;
        }
        Throwable cause = ex.getCause();
        if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
            return true;
        }
        String body = ex.getResponseBody();
        String msg = ex.getMessage();
        String combined = ((body != null ? body : "") + " " + (msg != null ? msg : "")).toLowerCase(Locale.ROOT);
        return combined.contains("timeout") || combined.contains("timed out");
    }

    private DeviceProfileInfo resolveDeviceProfile(String tbProfileType) {
        try {
            if (tbProfileType == null || tbProfileType.isBlank() || "DEFAULT".equalsIgnoreCase(tbProfileType)) {
                DeviceProfileInfo defaultProfile = tbClient.getDefaultDeviceProfileInfo();
                if (defaultProfile == null || defaultProfile.getId() == null) {
                    throw new BadRequestException("ota.error.device_profile_not_found", String.valueOf(tbProfileType));
                }
                return defaultProfile;
            }

            PageDataDeviceProfileInfo page = tbClient.getDeviceProfileInfos(
                    ThingsboardApi.GetDeviceProfileInfosArgs.builder()
                            .pageSize(50)
                            .page(0)
                            .textSearch(tbProfileType)
                            .build()
            );
            List<DeviceProfileInfo> profiles = (page != null && page.getData() != null) ? page.getData() : List.of();
            return profiles.stream()
                    .filter(p -> tbProfileType.equals(p.getName()))
                    .findFirst()
                    .or(() -> profiles.stream()
                            .filter(p -> tbProfileType.equalsIgnoreCase(p.getName()))
                            .findFirst())
                    .filter(p -> p.getId() != null)
                    .orElseThrow(() -> new BadRequestException("ota.error.device_profile_not_found", tbProfileType));
        } catch (ApiException ex) {
            throw new ThingsboardApiException("ThingsBoard getDeviceProfileInfos failed (HTTP " + ex.getCode() + ")", ex);
        }
    }

    private void deleteOtaPackageSafely(String otaPackageId) {
        if (otaPackageId == null || otaPackageId.isBlank()) {
            return;
        }
        try {
            tbClient.deleteOtaPackage(
                    ThingsboardApi.DeleteOtaPackageArgs.builder()
                            .otaPackageId(otaPackageId)
                            .build()
            );
        } catch (ApiException ex) {
            if (ex.getCode() == 404) {
                log.debug("ThingsBoard OTA package {} already absent during rollback", otaPackageId);
                return;
            }
            log.warn("Failed to rollback ThingsBoard OTA package {} (HTTP {}): {}",
                    otaPackageId, ex.getCode(), ex.getMessage());
        } catch (Exception ex) {
            log.warn("Unexpected error rolling back ThingsBoard OTA package {}: {}", otaPackageId, ex.getMessage());
        }
    }

    private static boolean isDuplicateOtaError(ApiException ex) {
        if (ex.getCode() == 409) {
            return true;
        }
        String body = ex.getResponseBody();
        String msg = ex.getMessage();
        String combined = ((body != null ? body : "") + " " + (msg != null ? msg : "")).toLowerCase(Locale.ROOT);
        return ex.getCode() == 400 && (combined.contains("already exists") || combined.contains("duplicate"));
    }

    private static void cleanupTempFile(Path tempFile, Path tempDir) {
        if (tempFile != null) {
            try {
                Files.deleteIfExists(tempFile);
            } catch (IOException ex) {
                log.debug("Failed to delete temporary OTA file {}: {}", tempFile, ex.getMessage());
            }
        }
        if (tempDir != null) {
            try {
                Files.deleteIfExists(tempDir);
            } catch (IOException ex) {
                log.debug("Failed to delete temporary OTA directory {}: {}", tempDir, ex.getMessage());
            }
        }
    }

    private String generateToken(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(TOKEN_ALPHABET.charAt(secureRandom.nextInt(TOKEN_ALPHABET.length())));
        }
        return sb.toString();
    }
}