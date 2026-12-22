package vn.edu.hust.smarthome.dto.fcm;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.common.logging.LogMasker;
import vn.edu.hust.smarthome.entity.UserFcmTokenEntity;
import vn.edu.hust.smarthome.entity.enums.FcmPlatform;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FcmTokenResponse {

    @JsonProperty("id")
    private Long id;

    @JsonProperty("platform")
    private FcmPlatform platform;

    @JsonProperty("device_identifier")
    private String deviceIdentifier;

    @JsonProperty("device_name")
    private String deviceName;

    @JsonProperty("token_preview")
    private String tokenPreview;

    @JsonProperty("is_active")
    private Boolean isActive;

    @JsonProperty("last_used_at")
    private Instant lastUsedAt;

    @JsonProperty("created_at")
    private Instant createdAt;

    public static FcmTokenResponse from(UserFcmTokenEntity entity) {
        return FcmTokenResponse.builder()
                .id(entity.getId())
                .platform(entity.getPlatform())
                .deviceIdentifier(entity.getDeviceIdentifier())
                .deviceName(entity.getDeviceName())
                .tokenPreview(LogMasker.maskToken(entity.getToken()))
                .isActive(entity.getIsActive())
                .lastUsedAt(entity.getLastUsedAt())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
