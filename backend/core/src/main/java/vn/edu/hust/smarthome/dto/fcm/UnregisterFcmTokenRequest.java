package vn.edu.hust.smarthome.dto.fcm;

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
public class UnregisterFcmTokenRequest {

    @NotBlank(message = "FCM token must not be blank")
    @Size(max = 512, message = "FCM token must not exceed 512 characters")
    @JsonProperty("token")
    private String token;
}
