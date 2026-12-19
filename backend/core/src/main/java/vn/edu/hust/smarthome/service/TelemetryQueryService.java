package vn.edu.hust.smarthome.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.telemetry.DeviceAttributesResponse;
import vn.edu.hust.smarthome.dto.telemetry.DeviceLatestTelemetryResponse;
import vn.edu.hust.smarthome.dto.telemetry.TelemetryHistoryResponse;
import vn.edu.hust.smarthome.dto.telemetry.TelemetryPointResponse;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.DeviceLatestStateEntity;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class TelemetryQueryService {

    private static final Set<String> ALLOWED_SCOPES = Set.of("CLIENT_SCOPE", "SERVER_SCOPE", "SHARED_SCOPE");
    private static final Set<String> ALLOWED_AGGS = Set.of("NONE", "MIN", "MAX", "AVG", "SUM", "COUNT");

    private final DeviceRepository deviceRepository;
    private final DeviceLatestStateRepository deviceLatestStateRepository;
    private final ThingsboardGateway thingsboardGateway;
    private final StringRedisTemplate stringRedisTemplate;
    private final JsonMapper jsonMapper;
    private final SmarthomeProperties properties;

    @Transactional(readOnly = true)
    public TelemetryHistoryResponse getTelemetryHistory(
            String deviceId,
            String keysParam,
            Instant startTs,
            Instant endTs,
            Long intervalMs,
            String agg,
            Integer limit
    ) {
        if (startTs == null || endTs == null || !startTs.isBefore(endTs)) {
            throw new BadRequestException("telemetry.error.invalid_time_range");
        }

        int maxLimit = properties.getTelemetry().getHistoryMaxLimit();
        int effectiveLimit = (limit == null || limit <= 0) ? Math.min(500, maxLimit) : limit;
        if (effectiveLimit > maxLimit) {
            throw new BadRequestException("telemetry.error.limit_exceeded", maxLimit);
        }

        String normalizedAgg = (agg == null || agg.isBlank()) ? "NONE" : agg.trim().toUpperCase();
        if (!ALLOWED_AGGS.contains(normalizedAgg)) {
            throw new BadRequestException("telemetry.error.invalid_agg", normalizedAgg);
        }

        DeviceEntity device = findDeviceOrThrow(deviceId);
        List<String> keys = parseKeys(keysParam);

        String cacheKey = "telemetry:hist:" + device.getId() + ":" + sha256Short(
                String.join(",", keys) + "|" + startTs.toEpochMilli() + "|" + endTs.toEpochMilli()
                        + "|" + intervalMs + "|" + normalizedAgg + "|" + effectiveLimit
        );

        TelemetryHistoryResponse cached = readCache(cacheKey, TelemetryHistoryResponse.class);
        if (cached != null) {
            return cached;
        }

        Map<String, List<ThingsboardGateway.TbTimeseriesPoint>> rawSeries = thingsboardGateway.getTimeseriesHistory(
                device.getTbDeviceId(),
                keys,
                startTs,
                endTs,
                intervalMs,
                normalizedAgg,
                effectiveLimit
        );

        Map<String, List<TelemetryPointResponse>> series = new LinkedHashMap<>();
        for (Map.Entry<String, List<ThingsboardGateway.TbTimeseriesPoint>> entry : rawSeries.entrySet()) {
            List<TelemetryPointResponse> points = entry.getValue().stream()
                    .map(pt -> new TelemetryPointResponse(pt.ts(), pt.value()))
                    .toList();
            series.put(entry.getKey(), points);
        }

        TelemetryHistoryResponse response = new TelemetryHistoryResponse(
                device.getId(),
                device.getTbDeviceId(),
                startTs,
                endTs,
                normalizedAgg,
                intervalMs,
                series
        );
        writeCache(cacheKey, response, Duration.ofSeconds(properties.getTelemetry().getHistoryCacheTtlSeconds()));
        return response;
    }

    @Transactional(readOnly = true)
    public DeviceLatestTelemetryResponse getLatestTelemetry(String deviceId, String keysParam, boolean refresh) {
        DeviceEntity device = findDeviceOrThrow(deviceId);
        if (!refresh) {
            DeviceLatestStateEntity latest = deviceLatestStateRepository.findById(device.getId()).orElse(null);
            Map<String, Object> values = (latest != null && latest.getTelemetryJson() != null)
                    ? latest.getTelemetryJson()
                    : Map.of();
            List<String> keys = parseKeys(keysParam);
            if (!keys.isEmpty() && !values.isEmpty()) {
                Map<String, Object> filtered = new LinkedHashMap<>();
                for (String key : keys) {
                    if (values.containsKey(key)) {
                        filtered.put(key, values.get(key));
                    }
                }
                values = filtered;
            }
            return new DeviceLatestTelemetryResponse(
                    device.getId(),
                    "LOCAL_READ_MODEL",
                    latest != null ? latest.getLastTelemetryTs() : null,
                    values
            );
        }

        List<String> keys = parseKeys(keysParam);
        Map<String, ThingsboardGateway.TbTimeseriesPoint> tbLatest =
                thingsboardGateway.getLatestTimeseries(device.getTbDeviceId(), keys);
        Map<String, Object> values = new LinkedHashMap<>();
        Instant maxTs = null;
        for (Map.Entry<String, ThingsboardGateway.TbTimeseriesPoint> entry : tbLatest.entrySet()) {
            values.put(entry.getKey(), entry.getValue().value());
            Instant ts = entry.getValue().ts();
            if (ts != null && (maxTs == null || ts.isAfter(maxTs))) {
                maxTs = ts;
            }
        }
        return new DeviceLatestTelemetryResponse(device.getId(), "THINGSBOARD_API", maxTs, values);
    }

    @Transactional(readOnly = true)
    public DeviceAttributesResponse getDeviceAttributes(String deviceId, String scope, String keysParam) {
        String normalizedScope = (scope == null || scope.isBlank()) ? "CLIENT_SCOPE" : scope.trim().toUpperCase();
        if (!ALLOWED_SCOPES.contains(normalizedScope)) {
            throw new BadRequestException("telemetry.error.invalid_scope", normalizedScope);
        }

        DeviceEntity device = findDeviceOrThrow(deviceId);
        List<String> keys = parseKeys(keysParam);

        String cacheKey = "telemetry:attr:" + device.getId() + ":" + normalizedScope + ":" + sha256Short(String.join(",", keys));
        DeviceAttributesResponse cached = readCache(cacheKey, DeviceAttributesResponse.class);
        if (cached != null) {
            return cached;
        }

        Map<String, Object> attrs = thingsboardGateway.getAttributesByScope(device.getTbDeviceId(), normalizedScope, keys);
        DeviceAttributesResponse response = new DeviceAttributesResponse(device.getId(), normalizedScope, attrs);
        writeCache(cacheKey, response, Duration.ofSeconds(properties.getTelemetry().getAttributesCacheTtlSeconds()));
        return response;
    }

    private DeviceEntity findDeviceOrThrow(String deviceId) {
        return deviceRepository.findById(deviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Device", "id", deviceId));
    }

    private static List<String> parseKeys(String keysParam) {
        if (keysParam == null || keysParam.isBlank()) {
            return List.of();
        }
        return Arrays.stream(keysParam.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }

    private <T> T readCache(String key, Class<T> type) {
        try {
            String raw = stringRedisTemplate.opsForValue().get(key);
            if (raw == null || raw.isBlank()) {
                return null;
            }
            return jsonMapper.readValue(raw, type);
        } catch (Exception ex) {
            log.debug("Redis cache read failed for key={}: {}", key, ex.getMessage());
            return null;
        }
    }

    private void writeCache(String key, Object value, Duration ttl) {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            return;
        }
        try {
            stringRedisTemplate.opsForValue().set(key, jsonMapper.writeValueAsString(value), ttl);
        } catch (Exception ex) {
            log.debug("Redis cache write failed for key={}: {}", key, ex.getMessage());
        }
    }

    private static String sha256Short(String input) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 16);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
