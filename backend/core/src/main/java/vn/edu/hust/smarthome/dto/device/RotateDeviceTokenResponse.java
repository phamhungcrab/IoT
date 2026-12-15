package vn.edu.hust.smarthome.dto.device;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RotateDeviceTokenResponse {

    @JsonProperty("device_id")
    private String deviceId;

    @JsonProperty("tb_device_id")
    private String tbDeviceId;

    @JsonProperty("mqtt_host")
    private String mqttHost;

    @JsonProperty("mqtt_port")
    private int mqttPort;

    @JsonProperty("access_token")
    private String accessToken;

    @JsonProperty("rotated_at")
    private Instant rotatedAt;
}
