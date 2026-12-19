package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.telemetry.DeviceAttributesResponse;
import vn.edu.hust.smarthome.dto.telemetry.DeviceLatestTelemetryResponse;
import vn.edu.hust.smarthome.dto.telemetry.TelemetryHistoryResponse;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.DeviceLatestStateEntity;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.service.TelemetryQueryService;
import vn.edu.hust.smarthome.service.ThingsboardGateway;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TelemetryQueryServiceTest {

    @Mock
    private DeviceRepository deviceRepository;
    @Mock
    private DeviceLatestStateRepository deviceLatestStateRepository;
    @Mock
    private ThingsboardGateway thingsboardGateway;
    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private TelemetryQueryService service;
    private DeviceEntity device;

    @BeforeEach
    void setUp() {
        SmarthomeProperties properties = new SmarthomeProperties();
        properties.getTelemetry().setHistoryMaxLimit(1000);
        properties.getTelemetry().setHistoryCacheTtlSeconds(15);
        properties.getTelemetry().setAttributesCacheTtlSeconds(30);

        service = new TelemetryQueryService(
                deviceRepository,
                deviceLatestStateRepository,
                thingsboardGateway,
                stringRedisTemplate,
                JsonMapper.builder().build(),
                properties
        );
        device = DeviceEntity.builder().id("dev-1").tbDeviceId("tb-1").build();
    }

    @Test
    void getTelemetryHistory_InvalidRangeAndLimit_ThrowsBadRequest() {
        Instant now = Instant.now();
        assertThrows(BadRequestException.class,
                () -> service.getTelemetryHistory("dev-1", "temp", now, now, null, "NONE", 10));
        assertThrows(BadRequestException.class,
                () -> service.getTelemetryHistory("dev-1", "temp", now.minusSeconds(60), now, null, "NONE", 5000));
        assertThrows(BadRequestException.class,
                () -> service.getTelemetryHistory("dev-1", "temp", now.minusSeconds(60), now, null, "INVALID", 10));
    }

    @Test
    void getTelemetryHistory_CacheMiss_FetchesFromThingsboardAndCaches() {
        Instant start = Instant.parse("2026-12-19T00:00:00Z");
        Instant end = Instant.parse("2026-12-20T00:00:00Z");
        when(deviceRepository.findById("dev-1")).thenReturn(Optional.of(device));
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(thingsboardGateway.getTimeseriesHistory("tb-1", List.of("temperature_c"), start, end, 60000L, "AVG", 500))
                .thenReturn(Map.of("temperature_c", List.of(new ThingsboardGateway.TbTimeseriesPoint(start, 27.5))));

        TelemetryHistoryResponse res = service.getTelemetryHistory(
                "dev-1", "temperature_c", start, end, 60000L, "AVG", 500
        );

        assertEquals("dev-1", res.deviceId());
        assertEquals(27.5, res.series().get("temperature_c").get(0).value());
        verify(valueOperations).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void getLatestTelemetry_LocalVsThingsboardRefresh() {
        Instant ts = Instant.parse("2026-12-20T00:00:00Z");
        when(deviceRepository.findById("dev-1")).thenReturn(Optional.of(device));
        when(deviceLatestStateRepository.findById("dev-1")).thenReturn(Optional.of(
                DeviceLatestStateEntity.builder()
                        .deviceId("dev-1")
                        .telemetryJson(Map.of("temperature_c", 26.0, "humidity_pct", 60.0))
                        .lastTelemetryTs(ts)
                        .build()
        ));

        DeviceLatestTelemetryResponse local = service.getLatestTelemetry("dev-1", "temperature_c", false);
        assertEquals("LOCAL_READ_MODEL", local.source());
        assertEquals(1, local.values().size());
        assertEquals(26.0, local.values().get("temperature_c"));

        when(thingsboardGateway.getLatestTimeseries("tb-1", List.of()))
                .thenReturn(Map.of("temperature_c", new ThingsboardGateway.TbTimeseriesPoint(ts, 27.0)));
        DeviceLatestTelemetryResponse remote = service.getLatestTelemetry("dev-1", null, true);
        assertEquals("THINGSBOARD_API", remote.source());
        assertEquals(27.0, remote.values().get("temperature_c"));
    }

    @Test
    void getDeviceAttributes_InvalidScope_ThrowsBadRequest() {
        assertThrows(BadRequestException.class,
                () -> service.getDeviceAttributes("dev-1", "BAD_SCOPE", null));
    }

    @Test
    void getDeviceAttributes_ValidScope_ReturnsFromThingsboard() {
        when(deviceRepository.findById("dev-1")).thenReturn(Optional.of(device));
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(thingsboardGateway.getAttributesByScope("tb-1", "SERVER_SCOPE", List.of("active")))
                .thenReturn(Map.of("active", true));

        DeviceAttributesResponse res = service.getDeviceAttributes("dev-1", "SERVER_SCOPE", "active");
        assertEquals("SERVER_SCOPE", res.scope());
        assertEquals(true, res.attributes().get("active"));
    }
}
