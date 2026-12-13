package vn.edu.hust.smarthome.dto.device;

import com.fasterxml.jackson.annotation.JsonProperty;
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
public class PatchDeviceRequest {

    @JsonProperty("room_id")
    private Long roomId;

    @JsonProperty("clear_room")
    private Boolean clearRoom;

    @JsonProperty("name")
    @Size(min = 1, max = 120)
    private String name;

    @JsonProperty("tb_device_id")
    @Size(min = 1, max = 64)
    private String tbDeviceId;

    @JsonProperty("tb_device_name")
    @Size(min = 1, max = 100)
    private String tbDeviceName;

    @JsonProperty("device_type")
    private DeviceType deviceType;
}
