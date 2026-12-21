package vn.edu.hust.smarthome.dto.stream;

import com.fasterxml.jackson.annotation.JsonProperty;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;

import java.time.Instant;

public record LifecycleStreamMessage(
        @JsonProperty("event_type") String eventType,
        @JsonProperty("home_id") Long homeId,
        @JsonProperty("room_id") Long roomId,
        @JsonProperty("device_id") String deviceId,
        @JsonProperty("tb_device_id") String tbDeviceId,
        @JsonProperty("connection_status") ConnectionStatus connectionStatus,
        @JsonProperty("last_seen_at") Instant lastSeenAt,
        @JsonProperty("ts") Instant ts
) {
    public static final String EVENT_TYPE = "LIFECYCLE";
}
