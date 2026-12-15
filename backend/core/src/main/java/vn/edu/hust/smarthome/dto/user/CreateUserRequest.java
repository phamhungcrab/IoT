package vn.edu.hust.smarthome.dto.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.entity.enums.SystemRole;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateUserRequest {

    @JsonProperty("username")
    @NotBlank(message = "Username is required")
    @Size(min = 3, max = 50)
    @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "must contain only letters, digits, '.', '_', or '-'")
    private String username;

    @JsonProperty("email")
    @NotBlank(message = "Email is required")
    @Email
    @Size(max = 120)
    private String email;

    @JsonProperty("password")
    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 100)
    private String password;

    @JsonProperty("full_name")
    @NotBlank(message = "Full name is required")
    @Size(max = 120)
    private String fullName;

    @JsonProperty("system_role")
    private SystemRole systemRole;

    @JsonProperty("is_active")
    private Boolean isActive;
}
