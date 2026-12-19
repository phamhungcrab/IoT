package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hust.smarthome.entity.DeviceLatestStateEntity;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface DeviceLatestStateRepository extends JpaRepository<DeviceLatestStateEntity, String> {

    List<DeviceLatestStateEntity> findByDeviceIdIn(Collection<String> deviceIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT INTO device_latest_state (device_id, telemetry_json, last_telemetry_ts, updated_at)
            VALUES (:deviceId, CAST(:telemetryJson AS jsonb), :lastTelemetryTs, :updatedAt)
            ON CONFLICT (device_id) DO UPDATE
            SET telemetry_json = device_latest_state.telemetry_json || EXCLUDED.telemetry_json,
                last_telemetry_ts = EXCLUDED.last_telemetry_ts,
                updated_at = EXCLUDED.updated_at
            WHERE device_latest_state.last_telemetry_ts IS NULL
               OR EXCLUDED.last_telemetry_ts >= device_latest_state.last_telemetry_ts
            """, nativeQuery = true)
    int upsertLatestState(
            @Param("deviceId") String deviceId,
            @Param("telemetryJson") String telemetryJson,
            @Param("lastTelemetryTs") Instant lastTelemetryTs,
            @Param("updatedAt") Instant updatedAt
    );
}
