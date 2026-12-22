package vn.edu.hust.smarthome.dto.fcm;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.entity.enums.FcmPlatform;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegisterFcmTokenRequest {

    @NotBlank(message = "FCM token must not be blank")
    @Size(max = 512, message = "FCM token must not exceed 512 characters")
    @JsonProperty("token")
    private String token;

    @NotNull(message = "Platform must not be null")
    @JsonProperty("platform")
    private FcmPlatform platform;

    @Size(max = 128, message = "Device identifier must not exceed 128 characters")
    @JsonProperty("device_identifier")
    private String deviceIdentifier;

    @Size(max = 120, message = "Device name must not exceed 120 characters")
    @JsonProperty("device_name")
    private String deviceName;
}
