package vn.edu.hust.smarthome.dto.device;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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
}
