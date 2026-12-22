package vn.edu.hust.smarthome.dto.stream;

import com.fasterxml.jackson.annotation.JsonProperty;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;

import java.time.Instant;
import java.util.Map;

public record SecurityAlertStreamMessage(
        @JsonProperty("event_type") String eventType,
        @JsonProperty("alert_id") String alertId,
        @JsonProperty("home_id") Long homeId,
        @JsonProperty("device_id") String deviceId,
        @JsonProperty("alert_type") AlertType alertType,
        @JsonProperty("severity") AlertSeverity severity,
        @JsonProperty("status") String status,
        @JsonProperty("is_cleared") Boolean isCleared,
        @JsonProperty("message") String message,
        @JsonProperty("raw_context") Map<String, Object> rawContext,
        @JsonProperty("created_at") Instant createdAt
) {
    public static final String EVENT_TYPE = "SECURITY_ALERT";
}
