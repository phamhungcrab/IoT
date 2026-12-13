package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.edu.hust.smarthome.entity.TelemetryRecordEntity;

import java.time.Instant;
import java.util.List;

public interface TelemetryRecordRepository extends JpaRepository<TelemetryRecordEntity, Long> {

    List<TelemetryRecordEntity> findByDeviceIdAndMetricKeyAndTsBetweenOrderByTsAsc(
            String deviceId,
            String metricKey,
            Instant startTs,
            Instant endTs
    );
}
