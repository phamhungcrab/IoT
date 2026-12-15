package vn.edu.hust.smarthome.dto.device;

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
public class RegisterX509DeviceRequest {

    @JsonProperty("device_name")
    @NotBlank(message = "Device name is required")
    @Size(max = 120)
    private String deviceName;

    @JsonProperty("room_id")
    private Long roomId;

    @JsonProperty("nonce")
    @NotBlank(message = "Nonce is required")
    @Size(max = 128)
    private String nonce;

    @JsonProperty("device_cert")
    @NotBlank(message = "Device X.509 certificate is required")
    @Size(max = 16384)
    private String deviceCert;

    @JsonProperty("intermediate_cert")
    @Size(max = 8192)
    private String intermediateCert;

    @JsonProperty("signature")
    @NotBlank(message = "ECDSA signature is required")
    @Size(max = 512)
    private String signature;
}
