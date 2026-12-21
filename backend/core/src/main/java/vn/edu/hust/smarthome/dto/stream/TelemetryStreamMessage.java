package vn.edu.hust.smarthome.dto.stream;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.Map;

public record TelemetryStreamMessage(
        @JsonProperty("event_type") String eventType,
        @JsonProperty("home_id") Long homeId,
        @JsonProperty("room_id") Long roomId,
        @JsonProperty("device_id") String deviceId,
        @JsonProperty("tb_device_id") String tbDeviceId,
        @JsonProperty("ts") Instant ts,
        @JsonProperty("values") Map<String, Object> values
) {
    public static final String EVENT_TYPE = "TELEMETRY";
}
