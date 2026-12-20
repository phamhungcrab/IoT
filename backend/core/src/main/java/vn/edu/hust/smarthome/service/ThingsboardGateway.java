package vn.edu.hust.smarthome.service;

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
}
