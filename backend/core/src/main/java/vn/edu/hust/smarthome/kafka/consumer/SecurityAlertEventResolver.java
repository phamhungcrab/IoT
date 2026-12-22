package vn.edu.hust.smarthome.kafka.consumer;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.edu.hust.smarthome.dto.stream.SecurityAlertEvent;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;
import vn.edu.hust.smarthome.service.device.DeviceMetaCacheService;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class SecurityAlertEventResolver {

    private static final int MAX_MESSAGE_LENGTH = 500;
    private static final String DEFAULT_MESSAGE = "Security alert triggered";

    private final DeviceMetaCacheService deviceMetaCacheService;

    public Optional<SecurityAlert> resolve(SecurityAlertEvent event) {
        Map<String, Object> rawContext = event.rawContext() != null ? event.rawContext() : Map.of();

        Long homeId = event.homeId();
        String tbDeviceId = firstNonBlank(event.tbDeviceId(), nestedString(rawContext, "originator", "id"));
        String originatorName = firstNonBlank(
                stringValue(rawContext.get("originatorName")),
                stringValue(rawContext.get("originatorLabel")),
                stringValue(rawContext.get("originatorDisplayName"))
        );
        String tbDeviceName = firstNonBlank(event.tbDeviceName(), originatorName);

        String deviceId = null;
        String deviceName = null;

        if (tbDeviceId != null || tbDeviceName != null) {
            Optional<DeviceMetaCacheService.DeviceStreamMeta> metaOpt =
                    deviceMetaCacheService.resolve(tbDeviceId, tbDeviceName);
            if (metaOpt.isPresent()) {
                DeviceMetaCacheService.DeviceStreamMeta meta = metaOpt.get();
                homeId = meta.homeId();
                deviceId = meta.deviceId();
                deviceName = meta.deviceName();
            }
        }

        if (homeId == null) {
            return Optional.empty();
        }

        if (deviceName == null || deviceName.isBlank()) {
            deviceName = firstNonBlank(
                    stringValue(rawContext.get("originatorDisplayName")),
                    stringValue(rawContext.get("originatorLabel")),
                    stringValue(rawContext.get("originatorName")),
                    tbDeviceName
            );
        }

        String alertId = firstNonBlank(event.alertId(), nestedString(rawContext, "id", "id"));

        String rawAlertType = firstNonBlank(
                event.alertType(),
                stringValue(rawContext.get("type")),
                stringValue(rawContext.get("name"))
        );
        AlertType alertType = parseAlertType(rawAlertType);
        String alertTypeCode = rawAlertType != null
                ? rawAlertType.trim().toUpperCase(Locale.ROOT)
                : alertType.name();

        String rawSeverity = firstNonBlank(event.severity(), stringValue(rawContext.get("severity")));
        AlertSeverity severity = parseAlertSeverity(rawSeverity);

        String rawStatus = firstNonBlank(
                event.status(),
                stringValue(rawContext.get("status")),
                stringValue(rawContext.get("alarm_status")),
                stringValue(rawContext.get("alarmStatus"))
        );
        String status = rawStatus != null ? rawStatus.trim().toUpperCase(Locale.ROOT) : null;

        boolean cleared = Boolean.TRUE.equals(event.isCleared())
                || Boolean.TRUE.equals(booleanValue(rawContext.get("cleared")))
                || (status != null && status.startsWith("CLEARED"));

        boolean acknowledged = Boolean.TRUE.equals(booleanValue(rawContext.get("acknowledged")))
                || (status != null && status.endsWith("_ACK") && !status.endsWith("_UNACK"));

        String rawMessage = firstNonBlank(event.message(), nestedString(rawContext, "details", "data"));
        Instant createdAt = resolveEventTimestamp(event);

        return Optional.of(new SecurityAlert(
                alertId,
                homeId,
                deviceId,
                deviceName,
                alertType,
                alertTypeCode,
                severity,
                status,
                cleared,
                acknowledged,
                truncateMessage(rawMessage),
                rawContext,
                createdAt
        ));
    }

    public static Instant resolveEventTimestamp(SecurityAlertEvent event) {
        if (event.ts() != null) {
            return Instant.ofEpochMilli(event.ts());
        }
        Map<String, Object> rawContext = event.rawContext();
        if (rawContext != null) {
            Long fallbackTs = firstLong(
                    rawContext.get("endTs"),
                    rawContext.get("startTs"),
                    rawContext.get("createdTime")
            );
            if (fallbackTs != null) {
                return Instant.ofEpochMilli(fallbackTs);
            }
        }
        return Instant.now();
    }

    public static AlertType parseAlertType(String raw) {
        return RealTimeWsKafkaConsumer.parseAlertType(raw);
    }

    public static AlertSeverity parseAlertSeverity(String raw) {
        return RealTimeWsKafkaConsumer.parseAlertSeverity(raw);
    }

    public static String truncateMessage(String message) {
        if (message == null || message.isBlank()) {
            return DEFAULT_MESSAGE;
        }
        String trimmed = message.trim();
        return trimmed.length() <= MAX_MESSAGE_LENGTH ? trimmed : trimmed.substring(0, MAX_MESSAGE_LENGTH);
    }

    private static String nestedString(Map<String, Object> map, String outerKey, String innerKey) {
        Object outer = map.get(outerKey);
        if (outer instanceof Map<?, ?> innerMap) {
            return stringValue(innerMap.get(innerKey));
        }
        return null;
    }

    private static String stringValue(Object value) {
        if (value instanceof String str) {
            String trimmed = str.trim();
            return trimmed.isEmpty() ? null : trimmed;
        }
        return null;
    }

    private static Boolean booleanValue(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof String str) {
            if ("true".equalsIgnoreCase(str.trim())) {
                return Boolean.TRUE;
            }
            if ("false".equalsIgnoreCase(str.trim())) {
                return Boolean.FALSE;
            }
        }
        return null;
    }

    private static Long firstLong(Object... candidates) {
        for (Object candidate : candidates) {
            if (candidate instanceof Number num) {
                return num.longValue();
            }
        }
        return null;
    }

    private static String firstNonBlank(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate.trim();
            }
        }
        return null;
    }
}
