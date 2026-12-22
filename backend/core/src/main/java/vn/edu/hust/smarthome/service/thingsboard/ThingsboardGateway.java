package vn.edu.hust.smarthome.service.thingsboard;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public interface ThingsboardGateway {

    record TbProvisionCommand(
            String serialNumber,
            String deviceName,
            String tbProfileType,
            Long homeId,
            String modelCode,
            String certSerialNumber,
            String tbCustomerId
    ) {
    }

    record TbProvisionResult(
            String tbDeviceId,
            String tbDeviceName,
            String accessToken
    ) {
    }

    record TbTimeseriesPoint(
            Instant ts,
            Object value
    ) {
    }

    record TbOtaUploadCommand(
            String tbProfileType,
            String modelCode,
            String title,
            String version,
            String tag,
            String releaseNotes,
            String fileName,
            byte[] firmwareBytes,
            String checksumSha256,
            Map<String, Object> rpcSchema,
            String manifestHash
    ) {
    }

    record TbOtaUploadResult(
            String otaPackageId,
            String deviceProfileId,
            String title,
            String version,
            String tag,
            String fileName,
            long dataSize,
            String checksumAlgorithm,
            String checksumSha256,
            Instant createdAt
    ) {
    }

    record TbRpcCommand(
            String tbDeviceId,
            String method,
            Map<String, Object> params,
            int timeoutMs,
            boolean twoWay
    ) {
    }

    record TbRpcResult(
            boolean success,
            Map<String, Object> responsePayload,
            int latencyMs,
            String errorMessage,
            boolean timedOut
    ) {
    }

    record TbDeviceFirmwareSchema(
            String otaPackageId,
            String firmwareTitle,
            String firmwareVersion,
            String manifestHash,
            Map<String, Object> rpcSchema
    ) {
    }

    record TbManifestUpdateCommand(
            String otaPackageId,
            String tbProfileType,
            String modelCode,
            String title,
            String version,
            String tag,
            String releaseNotes,
            Map<String, Object> rpcSchema,
            String manifestHash
    ) {
    }

    record TbManifestUpdateResult(
            String otaPackageId,
            String deviceProfileId,
            String title,
            String version,
            String tag,
            Instant updatedAt
    ) {
    }

    record TbManifestDeleteCommand(
            String otaPackageId,
            String tbProfileType,
            String modelCode,
            String title,
            String version
    ) {
    }

    record TbManifestDeleteResult(
            String otaPackageId,
            String deviceProfileId,
            String modelCode,
            String title,
            String version,
            List<String> deletedKeys,
            Instant deletedAt
    ) {
    }

    TbProvisionResult provisionDevice(TbProvisionCommand command);

    String rotateAccessToken(String tbDeviceId);

    void deleteDeviceSafely(String tbDeviceId);

    Map<String, List<TbTimeseriesPoint>> getTimeseriesHistory(
            String tbDeviceId,
            List<String> keys,
            Instant startTs,
            Instant endTs,
            Long intervalMs,
            String agg,
            Integer limit
    );

    Map<String, TbTimeseriesPoint> getLatestTimeseries(String tbDeviceId, List<String> keys);

    Map<String, Object> getAttributesByScope(String tbDeviceId, String scope, List<String> keys);

    TbOtaUploadResult uploadOtaPackage(TbOtaUploadCommand command);

    TbManifestUpdateResult updateOtaPackageManifest(TbManifestUpdateCommand command);

    TbManifestDeleteResult deleteOtaPackageManifest(TbManifestDeleteCommand command);

    TbRpcResult sendDeviceRpc(TbRpcCommand command);

    TbDeviceFirmwareSchema getDeviceRpcSchema(
            String tbDeviceId,
            String tbProfileType,
            String reportedVersion,
            String reportedTitle
    );
}
