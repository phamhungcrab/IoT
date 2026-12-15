package vn.edu.hust.smarthome.dto.home;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.dto.user.UserSummaryResponse;
import vn.edu.hust.smarthome.entity.enums.HomeRole;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HomeResponse {

    @JsonProperty("id")
    private Long id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("address")
    private String address;

    @JsonProperty("primary_admin")
    private UserSummaryResponse primaryAdmin;

    @JsonProperty("invite_code")
    private String inviteCode;

    @JsonProperty("tb_customer_id")
    private String tbCustomerId;

    @JsonProperty("my_home_role")
    private HomeRole myHomeRole;

    @JsonProperty("member_count")
    private long memberCount;

    @JsonProperty("room_count")
    private long roomCount;

    @JsonProperty("device_count")
    private long deviceCount;

    @JsonProperty("created_at")
    private Instant createdAt;

    @JsonProperty("updated_at")
    private Instant updatedAt;
}
