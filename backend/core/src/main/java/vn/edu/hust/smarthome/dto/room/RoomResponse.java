package vn.edu.hust.smarthome.dto.room;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(description = "Thông tin chi tiết một phòng trong ngôi nhà")
public class RoomResponse {

    @JsonProperty("id")
    @Schema(description = "ID phòng", example = "1")
    private Long id;

    @JsonProperty("home_id")
    @Schema(description = "ID ngôi nhà chứa phòng", example = "1")
    private Long homeId;

    @JsonProperty("name")
    @Schema(description = "Tên phòng", example = "Phòng Khách")
    private String name;

    @JsonProperty("description")
    @Schema(description = "Mô tả phòng", example = "Khu vực đặt Node A (Môi trường & Tiện nghi)")
    private String description;

    @JsonProperty("device_count")
    @Schema(description = "Số lượng thiết bị đang gán vào phòng", example = "1")
    private long deviceCount;

    @JsonProperty("created_at")
    @Schema(description = "Thời điểm tạo phòng (UTC ISO-8601)", example = "2026-12-15T06:00:00Z")
    private Instant createdAt;

    @JsonProperty("updated_at")
    @Schema(description = "Thời điểm cập nhật phòng gần nhất (UTC ISO-8601)", example = "2026-12-15T06:00:00Z")
    private Instant updatedAt;
}
