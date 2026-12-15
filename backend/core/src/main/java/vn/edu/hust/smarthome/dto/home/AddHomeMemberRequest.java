package vn.edu.hust.smarthome.dto.home;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.entity.enums.HomeRole;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AddHomeMemberRequest {

    @JsonProperty("user_id")
    private Long userId;

    @JsonProperty("username_or_email")
    @Size(max = 120)
    private String usernameOrEmail;

    @JsonProperty("home_role")
    private HomeRole homeRole;
}
