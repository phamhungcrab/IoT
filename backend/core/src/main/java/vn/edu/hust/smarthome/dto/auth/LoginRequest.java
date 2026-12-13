package vn.edu.hust.smarthome.dto.auth;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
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
public class LoginRequest {

    @JsonProperty("username_or_email")
    @NotBlank(message = "Username or email is required")
    @JsonAlias({"username", "email"})
    private String usernameOrEmail;

    @JsonProperty("password")
    @NotBlank(message = "Password is required")
    private String password;
}
