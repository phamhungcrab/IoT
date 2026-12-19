package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hust.smarthome.entity.TelemetryRecordEntity;

import java.time.Instant;
import java.util.List;

/**
 * @deprecated Phase 1 stops writing to {@code telemetry_records}; use {@code TelemetryQueryService}
 * (ThingsBoard REST API) for historical telemetry queries.
 */
@Deprecated
public interface TelemetryRecordRepository extends JpaRepository<TelemetryRecordEntity, Long> {

    interface TelemetryBucketProjection {
        Instant getBucketTs();

        Double getAvgValue();

        Double getMinValue();

        Double getMaxValue();

        Long getSampleCount();
    }

    List<TelemetryRecordEntity> findByDeviceIdAndMetricKeyAndTsBetweenOrderByTsAsc(
            String deviceId,
            String metricKey,
            Instant startTs,
            Instant endTs
    );

    /**
     * @deprecated Phase 1 stops writing time-series rows to {@code telemetry_records};
     * query historical telemetry via ThingsBoard REST API instead.
     */
    @Deprecated
    @Query(value = """
            SELECT
                date_bin(make_interval(secs => :bucketSeconds), ts, TIMESTAMP '1970-01-01 00:00:00') AS bucketTs,
                AVG(value_num) AS avgValue,
                MIN(value_num) AS minValue,
                MAX(value_num) AS maxValue,
                COUNT(*) AS sampleCount
            FROM telemetry_records
            WHERE device_id = :deviceId
              AND metric_key = :metricKey
              AND ts >= :startTs
              AND ts <= :endTs
              AND value_num IS NOT NULL
            GROUP BY bucketTs
            ORDER BY bucketTs ASC
            """, nativeQuery = true)
    List<TelemetryBucketProjection> queryAggregatedHistory(
            @Param("deviceId") String deviceId,
            @Param("metricKey") String metricKey,
            @Param("startTs") Instant startTs,
            @Param("endTs") Instant endTs,
            @Param("bucketSeconds") int bucketSeconds
    );
}
