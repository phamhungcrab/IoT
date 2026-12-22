package vn.edu.hust.smarthome.dto.auth;

import com.fasterxml.jackson.annotation.JsonProperty;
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
public class LogoutRequest {

    @JsonProperty("refresh_token")
    private String refreshToken;

    @JsonProperty("logout_all")
    private Boolean logoutAll;

    @JsonProperty("fcm_token")
    private String fcmToken;
}
