package vn.edu.hust.smarthome.dto.device;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.entity.enums.DeviceType;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProvisionedDeviceCredentialsResponse {

    @JsonProperty("device_id")
    private String deviceId;

    @JsonProperty("tb_device_id")
    private String tbDeviceId;

    @JsonProperty("serial_number")
    private String serialNumber;

    @JsonProperty("model_code")
    private String modelCode;

    @JsonProperty("device_type")
    private DeviceType deviceType;

    @JsonProperty("mqtt_host")
    private String mqttHost;

    @JsonProperty("mqtt_port")
    private int mqttPort;

    @JsonProperty("mqtt_scheme")
    private String mqttScheme;

    @JsonProperty("access_token")
    private String accessToken;
}
