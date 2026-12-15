package vn.edu.hust.smarthome.dto.device;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;

import java.time.Instant;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeviceResponse {

    @JsonProperty("id")
    private String id;

    @JsonProperty("home_id")
    private Long homeId;

    @JsonProperty("room_id")
    private Long roomId;

    @JsonProperty("room_name")
    private String roomName;

    @JsonProperty("name")
    private String name;

    @JsonProperty("tb_device_id")
    private String tbDeviceId;

    @JsonProperty("tb_device_name")
    private String tbDeviceName;

    @JsonProperty("serial_number")
    private String serialNumber;

    @JsonProperty("model_code")
    private String modelCode;

    @JsonProperty("cert_serial_number")
    private String certSerialNumber;

    @JsonProperty("device_type")
    private DeviceType deviceType;

    @JsonProperty("connection_status")
    private ConnectionStatus connectionStatus;

    @JsonProperty("client_attributes")
    private Map<String, Object> clientAttributes;

    @JsonProperty("latest_telemetry")
    private Map<String, Object> latestTelemetry;

    @JsonProperty("last_telemetry_ts")
    private Instant lastTelemetryTs;

    @JsonProperty("last_seen_at")
    private Instant lastSeenAt;

    @JsonProperty("provisioned_at")
    private Instant provisionedAt;

    @JsonProperty("created_at")
    private Instant createdAt;

    @JsonProperty("updated_at")
    private Instant updatedAt;
}
