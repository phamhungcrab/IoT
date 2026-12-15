package vn.edu.hust.smarthome.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.entity.enums.RevokedCertLevel;

import java.time.Instant;

@Entity
@Table(name = "revoked_certificates")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RevokedCertificateEntity {

    @Id
    @Column(name = "cert_serial_number", nullable = false, length = 128)
    private String certSerialNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "cert_level", nullable = false, length = 20)
    private RevokedCertLevel certLevel;

    @Column(name = "device_serial_number", length = 64)
    private String deviceSerialNumber;

    @Column(name = "subject_dn", length = 255)
    private String subjectDn;

    @Column(name = "reason", nullable = false, length = 255)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "revoked_by")
    private UserEntity revokedBy;

    @Column(name = "revoked_at", nullable = false, updatable = false)
    private Instant revokedAt;

    @PrePersist
    protected void onCreate() {
        if (this.revokedAt == null) {
            this.revokedAt = Instant.now();
        }
    }
}
