package vn.edu.hust.smarthome.dto.telemetry;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record TelemetryHistoryResponse(
        @JsonProperty("device_id") String deviceId,
        @JsonProperty("tb_device_id") String tbDeviceId,
        @JsonProperty("start_ts") Instant startTs,
        @JsonProperty("end_ts") Instant endTs,
        @JsonProperty("agg") String agg,
        @JsonProperty("interval_ms") Long intervalMs,
        @JsonProperty("series") Map<String, List<TelemetryPointResponse>> series
) {
}
