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
@Schema(description = "Yêu cầu cập nhật toàn phần thông tin phòng")
public class UpdateRoomRequest {

    @JsonProperty("name")
    @NotBlank(message = "Room name is required")
    @Size(max = 120)
    @Schema(description = "Tên phòng mới (duy nhất trong phạm vi ngôi nhà)", example = "Phòng Khách Chính")
    private String name;

    @JsonProperty("description")
    @Size(max = 255)
    @Schema(description = "Mô tả phòng (null hoặc rỗng để xóa mô tả)", example = "Khu vực sinh hoạt chung tầng 1")
    private String description;
}
