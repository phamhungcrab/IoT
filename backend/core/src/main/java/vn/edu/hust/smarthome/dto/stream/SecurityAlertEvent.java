package vn.edu.hust.smarthome.dto.stream;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SecurityAlertEvent(
        @JsonProperty("schema_version") Integer schemaVersion,
        @JsonProperty("alert_id") String alertId,
        @JsonProperty("home_id") Long homeId,
        @JsonProperty("tb_device_id") String tbDeviceId,
        @JsonProperty("tb_device_name") String tbDeviceName,
        @JsonProperty("alert_type") String alertType,
        @JsonProperty("severity") String severity,
        @JsonProperty("status") String status,
        @JsonProperty("is_cleared") Boolean isCleared,
        @JsonProperty("message") String message,
        @JsonProperty("raw_context") Map<String, Object> rawContext,
        @JsonProperty("ts") Long ts
) {
}
