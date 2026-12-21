package vn.edu.hust.smarthome.dto.telemetry;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public record DeviceAttributesResponse(
        @JsonProperty("device_id") String deviceId,
        @JsonProperty("scope") String scope,
        @JsonProperty("attributes") Map<String, Object> attributes
) {
}
