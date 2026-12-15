package vn.edu.hust.smarthome.dto.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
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
public class UpdateMyProfileRequest {

    @JsonProperty("email")
    @Email
    @Size(max = 120)
    private String email;

    @JsonProperty("full_name")
    @Size(max = 120)
    private String fullName;
}
