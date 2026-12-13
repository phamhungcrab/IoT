package vn.edu.hust.smarthome.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hust.smarthome.entity.enums.EnvAutomationMode;
import vn.edu.hust.smarthome.entity.enums.SecurityMode;

import java.time.Instant;

@Entity
@Table(name = "automation_configs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AutomationConfigEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "home_id", nullable = false, unique = true)
    private HomeEntity home;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "security_mode", nullable = false, length = 20)
    private SecurityMode securityMode = SecurityMode.HOME;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "env_automation_mode", nullable = false, length = 20)
    private EnvAutomationMode envAutomationMode = EnvAutomationMode.AUTO;

    @Builder.Default
    @Column(name = "temp_high_threshold", nullable = false)
    private Double tempHighThreshold = 30.0;

    @Builder.Default
    @Column(name = "temp_low_threshold", nullable = false)
    private Double tempLowThreshold = 28.0;

    @Builder.Default
    @Column(name = "light_low_threshold", nullable = false)
    private Double lightLowThreshold = 100.0;

    @Builder.Default
    @Column(name = "light_high_threshold", nullable = false)
    private Double lightHighThreshold = 150.0;

    @Builder.Default
    @Column(name = "telemetry_interval_sec", nullable = false)
    private Integer telemetryIntervalSec = 5;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private UserEntity updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        if (this.updatedAt == null) {
            this.updatedAt = Instant.now();
        }
        if (this.securityMode == null) {
            this.securityMode = SecurityMode.HOME;
        }
        if (this.envAutomationMode == null) {
            this.envAutomationMode = EnvAutomationMode.AUTO;
        }
        if (this.tempHighThreshold == null) {
            this.tempHighThreshold = 30.0;
        }
        if (this.tempLowThreshold == null) {
            this.tempLowThreshold = 28.0;
        }
        if (this.lightLowThreshold == null) {
            this.lightLowThreshold = 100.0;
        }
        if (this.lightHighThreshold == null) {
            this.lightHighThreshold = 150.0;
        }
        if (this.telemetryIntervalSec == null) {
            this.telemetryIntervalSec = 5;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
