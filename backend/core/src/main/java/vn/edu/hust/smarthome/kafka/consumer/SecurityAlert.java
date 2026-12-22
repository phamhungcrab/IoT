package vn.edu.hust.smarthome.kafka.consumer;

import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;

import java.time.Instant;
import java.util.Map;

public record SecurityAlert(
        String alertId,
        Long homeId,
        String deviceId,
        String deviceName,
        AlertType alertType,
        String alertTypeCode,
        AlertSeverity severity,
        String status,
        boolean cleared,
        boolean acknowledged,
        String message,
        Map<String, Object> rawContext,
        Instant createdAt
) {
}
