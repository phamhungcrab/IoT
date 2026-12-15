package vn.edu.hust.smarthome.dto.home;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.dto.user.UserSummaryResponse;
import vn.edu.hust.smarthome.entity.enums.JoinRequestStatus;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HomeJoinRequestResponse {

    @JsonProperty("id")
    private Long id;

    @JsonProperty("home_id")
    private Long homeId;

    @JsonProperty("home_name")
    private String homeName;

    @JsonProperty("user")
    private UserSummaryResponse user;

    @JsonProperty("status")
    private JoinRequestStatus status;

    @JsonProperty("message")
    private String message;

    @JsonProperty("review_note")
    private String reviewNote;

    @JsonProperty("reviewed_by")
    private UserSummaryResponse reviewedBy;

    @JsonProperty("reviewed_at")
    private Instant reviewedAt;

    @JsonProperty("created_at")
    private Instant createdAt;

    @JsonProperty("updated_at")
    private Instant updatedAt;
}
