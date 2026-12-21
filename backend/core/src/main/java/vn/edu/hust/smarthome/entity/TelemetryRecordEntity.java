package vn.edu.hust.smarthome.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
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

import java.time.Instant;

/**
 * @deprecated Phase 1 stops writing to {@code telemetry_records} because ThingsBoard DB
 * already stores historical time-series telemetry. Table is retained temporarily for rollback safety.
 */
@Deprecated
@Entity
@Table(name = "telemetry_records")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TelemetryRecordEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "device_id", nullable = false)
    private DeviceEntity device;

    @Column(name = "metric_key", nullable = false, length = 64)
    private String metricKey;

    @Column(name = "value_num")
    private Double valueNum;

    @Column(name = "value_bool")
    private Boolean valueBool;

    @Column(name = "value_str", length = 255)
    private String valueStr;

    @Column(name = "ts", nullable = false)
    private Instant ts;

    @Column(name = "ingested_at", nullable = false, updatable = false)
    private Instant ingestedAt;

    @PrePersist
    protected void onCreate() {
        if (this.ingestedAt == null) {
            this.ingestedAt = Instant.now();
        }
    }
}
