package vn.edu.hust.smarthome.dto.room;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(description = "Yêu cầu cập nhật từng phần thông tin phòng")
public class PatchRoomRequest {

    @JsonProperty("name")
    @Size(min = 1, max = 120)
    @Schema(description = "Tên phòng mới (tùy chọn, không được chỉ chứa khoảng trắng)", example = "Phòng Làm Việc")
    private String name;

    @JsonProperty("description")
    @Size(max = 255)
    @Schema(description = "Mô tả mới (tùy chọn)", example = "Góc học tập & làm việc")
    private String description;

    @JsonProperty("clear_description")
    @Schema(description = "Đặt true để xóa mô tả phòng về null", example = "false")
    private Boolean clearDescription;
}
