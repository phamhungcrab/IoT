package vn.edu.hust.smarthome.dto.pki;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.entity.enums.RevokedCertLevel;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RevokedCertificateResponse {

    @JsonProperty("cert_serial_number")
    private String certSerialNumber;

    @JsonProperty("cert_level")
    private RevokedCertLevel certLevel;

    @JsonProperty("device_serial_number")
    private String deviceSerialNumber;

    @JsonProperty("subject_dn")
    private String subjectDn;

    @JsonProperty("reason")
    private String reason;

    @JsonProperty("revoked_by")
    private Long revokedBy;

    @JsonProperty("revoked_at")
    private Instant revokedAt;

    @JsonProperty("unbound_device_count")
    private int unboundDeviceCount;
}
