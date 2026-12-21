package vn.edu.hust.smarthome.dto.stream;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TbLifecycleEvent(
        @JsonProperty("schema_version") Integer schemaVersion,
        @JsonProperty("event_id") String eventId,
        @JsonProperty("msg_type") String msgType,
        @JsonProperty("tb_device_id") String tbDeviceId,
        @JsonProperty("tb_device_name") String tbDeviceName,
        @JsonProperty("ts") Long ts
) {
}
