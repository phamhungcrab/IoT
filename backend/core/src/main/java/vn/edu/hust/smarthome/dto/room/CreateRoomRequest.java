package vn.edu.hust.smarthome.dto.room;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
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
@Schema(description = "Yêu cầu tạo phòng mới trong ngôi nhà")
public class CreateRoomRequest {

    @JsonProperty("name")
    @NotBlank(message = "Room name is required")
    @Size(max = 120)
    @Schema(description = "Tên phòng (duy nhất trong phạm vi ngôi nhà)", example = "Phòng Ngủ")
    private String name;

    @JsonProperty("description")
    @Size(max = 255)
    @Schema(description = "Mô tả phòng", example = "Phòng ngủ tầng 2")
    private String description;
}
