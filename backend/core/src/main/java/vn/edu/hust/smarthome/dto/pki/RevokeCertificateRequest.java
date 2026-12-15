package vn.edu.hust.smarthome.dto.pki;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.entity.enums.RevokedCertLevel;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RevokeCertificateRequest {

    @JsonProperty("cert_serial_number")
    @NotBlank(message = "Certificate serial number is required")
    @Size(max = 128)
    private String certSerialNumber;

    @JsonProperty("cert_level")
    @NotNull(message = "Certificate level is required")
    private RevokedCertLevel certLevel;

    @JsonProperty("device_serial_number")
    @Size(max = 64)
    private String deviceSerialNumber;

    @JsonProperty("subject_dn")
    @Size(max = 255)
    private String subjectDn;

    @JsonProperty("reason")
    @NotBlank(message = "Revocation reason is required")
    @Size(max = 255)
    private String reason;

    @JsonProperty("unbind_active_devices")
    private Boolean unbindActiveDevices;
}
