package vn.edu.hust.smarthome.dto.stream;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TbTelemetryEvent(
        @JsonProperty("schema_version") Integer schemaVersion,
        @JsonProperty("event_id") String eventId,
        @JsonProperty("msg_type") String msgType,
        @JsonProperty("tb_device_id") String tbDeviceId,
        @JsonProperty("tb_device_name") String tbDeviceName,
        @JsonProperty("ts") Long ts,
        @JsonProperty("values") Map<String, Object> values
) {
}
