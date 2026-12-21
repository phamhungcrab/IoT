package vn.edu.hust.smarthome.dto.telemetry;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.Map;

public record DeviceLatestTelemetryResponse(
        @JsonProperty("device_id") String deviceId,
        @JsonProperty("source") String source,
        @JsonProperty("last_telemetry_ts") Instant lastTelemetryTs,
        @JsonProperty("values") Map<String, Object> values
) {
}
