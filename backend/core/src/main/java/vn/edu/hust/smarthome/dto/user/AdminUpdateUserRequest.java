package vn.edu.hust.smarthome.dto.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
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
public class AdminUpdateUserRequest {

    @JsonProperty("email")
    @Email
    @Size(max = 120)
    private String email;

    @JsonProperty("full_name")
    @Size(max = 120)
    private String fullName;

    @JsonProperty("password")
    @Size(min = 8, max = 100)
    private String password;

    @JsonProperty("system_role")
    private SystemRole systemRole;

    @JsonProperty("is_active")
    private Boolean isActive;
}
