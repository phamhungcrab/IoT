package vn.edu.hust.smarthome.service.fcm;

import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;

import java.time.Instant;

public record FcmAlertPayload(
        String alertId,
        Long homeId,
        String homeName,
        String deviceId,
        String deviceName,
        AlertType alertType,
        String alertTypeCode,
        AlertSeverity severity,
        String status,
        boolean cleared,
        String title,
        String body,
        String rawMessage,
        Instant createdAt
) {
}
