package vn.edu.hust.smarthome.dto.auth;

import com.fasterxml.jackson.annotation.JsonProperty;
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
public class HomeMembershipDto {

    @JsonProperty("home_id")
    private Long homeId;

    @JsonProperty("home_name")
    private String homeName;

    @JsonProperty("home_role")
    private HomeRole homeRole;
}
