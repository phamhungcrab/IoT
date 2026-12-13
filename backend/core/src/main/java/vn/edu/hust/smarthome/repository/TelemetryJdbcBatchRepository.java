package vn.edu.hust.smarthome.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class TelemetryJdbcBatchRepository {

    private final JdbcTemplate jdbcTemplate;

    public record TelemetryPoint(
            String deviceId,
            String metricKey,
            Double valueNum,
            Boolean valueBool,
            String valueStr,
            Instant ts
    ) {
    }

    public record TelemetryBucketPoint(
            Instant bucketTs,
            Double avgValue,
            Double minValue,
            Double maxValue,
            long sampleCount
    ) {
    }

    public void batchInsert(List<TelemetryPoint> points) {
        if (points == null || points.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO telemetry_records (device_id, metric_key, value_num, value_bool, value_str, ts, ingested_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        Timestamp ingestedAt = toUtcTimestamp(Instant.now());

        jdbcTemplate.batchUpdate(sql, points, 50, (PreparedStatement ps, TelemetryPoint point) -> {
            ps.setString(1, point.deviceId());
            ps.setString(2, point.metricKey());
            if (point.valueNum() != null) {
                ps.setDouble(3, point.valueNum());
            } else {
                ps.setNull(3, Types.DOUBLE);
            }
            if (point.valueBool() != null) {
                ps.setBoolean(4, point.valueBool());
            } else {
                ps.setNull(4, Types.BOOLEAN);
            }
            if (point.valueStr() != null) {
                ps.setString(5, point.valueStr());
            } else {
                ps.setNull(5, Types.VARCHAR);
            }
            ps.setTimestamp(6, toUtcTimestamp(point.ts()));
            ps.setTimestamp(7, ingestedAt);
        });
    }

    public void upsertLatestState(String deviceId, String telemetryJson, Instant lastTelemetryTs) {
        String sql = """
                INSERT INTO device_latest_state (device_id, telemetry_json, last_telemetry_ts, updated_at)
                VALUES (?, CAST(? AS jsonb), ?, ?)
                ON CONFLICT (device_id) DO UPDATE
                SET telemetry_json = device_latest_state.telemetry_json || EXCLUDED.telemetry_json,
                    last_telemetry_ts = GREATEST(
                        COALESCE(device_latest_state.last_telemetry_ts, EXCLUDED.last_telemetry_ts),
                        EXCLUDED.last_telemetry_ts
                    ),
                    updated_at = EXCLUDED.updated_at
                """;
        Timestamp nowUtc = toUtcTimestamp(Instant.now());
        jdbcTemplate.update(
                sql,
                deviceId,
                telemetryJson,
                lastTelemetryTs != null ? toUtcTimestamp(lastTelemetryTs) : null,
                nowUtc
        );
    }

    public List<TelemetryBucketPoint> queryAggregatedHistory(
            String deviceId,
            String metricKey,
            Instant startTs,
            Instant endTs,
            int bucketSeconds
    ) {
        if (bucketSeconds <= 0) {
            throw new IllegalArgumentException("bucketSeconds must be positive");
        }
        String sql = """
                SELECT
                    date_bin(make_interval(secs => ?), ts, TIMESTAMP '1970-01-01 00:00:00') AS bucket_ts,
                    AVG(value_num) AS avg_value,
                    MIN(value_num) AS min_value,
                    MAX(value_num) AS max_value,
                    COUNT(*) AS sample_count
                FROM telemetry_records
                WHERE device_id = ?
                  AND metric_key = ?
                  AND ts >= ?
                  AND ts <= ?
                  AND value_num IS NOT NULL
                GROUP BY bucket_ts
                ORDER BY bucket_ts ASC
                """;
        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new TelemetryBucketPoint(
                        rs.getObject("bucket_ts", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        rs.getObject("avg_value", Double.class),
                        rs.getObject("min_value", Double.class),
                        rs.getObject("max_value", Double.class),
                        rs.getLong("sample_count")
                ),
                bucketSeconds,
                deviceId,
                metricKey,
                toUtcTimestamp(startTs),
                toUtcTimestamp(endTs)
        );
    }

    private static Timestamp toUtcTimestamp(Instant instant) {
        return Timestamp.valueOf(LocalDateTime.ofInstant(instant, ZoneOffset.UTC));
    }
}
