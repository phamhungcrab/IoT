package vn.edu.hust.smarthome.dto.home;

import com.fasterxml.jackson.annotation.JsonProperty;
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
public class CreateJoinRequestByCodeRequest {

    @JsonProperty("invite_code")
    @NotBlank(message = "Invite code is required")
    @Size(min = 4, max = 16)
    private String inviteCode;

    @JsonProperty("message")
    @Size(max = 255)
    private String message;
}
