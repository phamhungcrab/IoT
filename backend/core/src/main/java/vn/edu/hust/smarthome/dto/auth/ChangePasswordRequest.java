package vn.edu.hust.smarthome.dto.auth;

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
public class ChangePasswordRequest {

    @JsonProperty("current_password")
    @NotBlank(message = "Current password is required")
    private String currentPassword;

    @JsonProperty("new_password")
    @NotBlank(message = "New password is required")
    @Size(min = 8, max = 100)
    private String newPassword;
}
