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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.entity.enums.DeviceType;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "devices")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeviceEntity {

    @Id
    @Column(name = "id", nullable = false, length = 64)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "home_id", nullable = false)
    private HomeEntity home;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id")
    private RoomEntity room;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "tb_device_id", nullable = false, unique = true, length = 64)
    private String tbDeviceId;

    @Column(name = "tb_device_name", nullable = false, unique = true, length = 100)
    private String tbDeviceName;

    @Column(name = "serial_number", nullable = false, unique = true, length = 64)
    private String serialNumber;

    @Column(name = "model_code", nullable = false, length = 64)
    private String modelCode;

    @Column(name = "cert_serial_number", nullable = false, unique = true, length = 128)
    private String certSerialNumber;

    @Column(name = "issuer_cert_serial", nullable = false, length = 128)
    private String issuerCertSerial;

    @Column(name = "cert_fingerprint_sha256", nullable = false, length = 64)
    private String certFingerprintSha256;

    @Column(name = "cert_not_after", nullable = false)
    private Instant certNotAfter;

    @Column(name = "provisioned_at", nullable = false, updatable = false)
    private Instant provisionedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "device_type", nullable = false, length = 30)
    private DeviceType deviceType;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "connection_status", nullable = false, length = 20)
    private ConnectionStatus connectionStatus = ConnectionStatus.OFFLINE;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "client_attributes", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> clientAttributes = new HashMap<>();

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.provisionedAt == null) {
            this.provisionedAt = now;
        }
        if (this.connectionStatus == null) {
            this.connectionStatus = ConnectionStatus.OFFLINE;
        }
        if (this.clientAttributes == null) {
            this.clientAttributes = new HashMap<>();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
