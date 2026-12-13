package vn.edu.hust.smarthome.dto.device;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
public class UpdateDeviceRequest {

    @JsonProperty("room_id")
    private Long roomId;

    @JsonProperty("name")
    @NotBlank(message = "Device name is required")
    @Size(max = 120)
    private String name;

    @JsonProperty("tb_device_id")
    @NotBlank(message = "ThingsBoard device ID is required")
    @Size(max = 64)
    private String tbDeviceId;

    @JsonProperty("tb_device_name")
    @NotBlank(message = "ThingsBoard device name is required")
    @Size(max = 100)
    private String tbDeviceName;

    @JsonProperty("device_type")
    @NotNull(message = "Device type is required")
    private DeviceType deviceType;
}
