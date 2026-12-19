package vn.edu.hust.smarthome.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.thingsboard.client.ApiException;
import org.thingsboard.client.ThingsboardClient;
import org.thingsboard.client.api.ThingsboardApi;
import org.thingsboard.client.model.AttributeData;
import org.thingsboard.client.model.CustomerId;
import org.thingsboard.client.model.Device;
import org.thingsboard.client.model.DeviceCredentials;
import org.thingsboard.client.model.DeviceCredentialsType;
import org.thingsboard.client.model.TsData;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.config.SmarthomeProperties;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ThingsboardService implements ThingsboardGateway {

    private static final String TOKEN_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private final ThingsboardClient tbClient;
    private final SmarthomeProperties properties;
    private final JsonMapper jsonMapper;
    private final SecureRandom secureRandom = new SecureRandom();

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
            throw new IllegalStateException("ThingsBoard saveDevice failed (HTTP " + ex.getCode() + ")", ex);
        }

        if (created == null || created.getId() == null) {
            throw new IllegalStateException("ThingsBoard API returned empty device ID");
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
                throw new IllegalStateException("ThingsBoard returned empty device credentials for " + tbDeviceId);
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
                throw new IllegalStateException("ThingsBoard credentials not found for device " + tbDeviceId);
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
            throw new IllegalStateException("ThingsBoard updateDeviceCredentials failed (HTTP " + ex.getCode() + ")", ex);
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
            throw new IllegalStateException("ThingsBoard getTimeseriesHistory failed (HTTP " + ex.getCode() + ")", ex);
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
            throw new IllegalStateException("ThingsBoard getLatestTimeseries failed (HTTP " + ex.getCode() + ")", ex);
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
            throw new IllegalStateException("ThingsBoard getAttributesByScope failed (HTTP " + ex.getCode() + ")", ex);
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