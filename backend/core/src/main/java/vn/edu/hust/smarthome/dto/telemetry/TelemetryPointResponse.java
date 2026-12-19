package vn.edu.hust.smarthome.dto.telemetry;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

public record TelemetryPointResponse(
        @JsonProperty("ts") Instant ts,
        @JsonProperty("value") Object value
) {
}
