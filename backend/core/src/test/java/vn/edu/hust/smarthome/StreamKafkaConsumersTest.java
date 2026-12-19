package vn.edu.hust.smarthome;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.stream.LifecycleStreamMessage;
import vn.edu.hust.smarthome.dto.stream.SecurityAlertStreamMessage;
import vn.edu.hust.smarthome.dto.stream.TelemetryStreamMessage;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.SecurityAlertEntity;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.SecurityAlertRepository;
import vn.edu.hust.smarthome.service.DeviceMetaCacheService;
import vn.edu.hust.smarthome.kafka.consumer.RealTimeWsKafkaConsumer;
import vn.edu.hust.smarthome.kafka.consumer.StateSyncKafkaConsumer;
import vn.edu.hust.smarthome.kafka.publisher.StreamBroadcastPublisher;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StreamKafkaConsumersTest {

    @Mock
    private DeviceMetaCacheService deviceMetaCacheService;
    @Mock
    private StreamBroadcastPublisher broadcastPublisher;
    @Mock
    private DeviceLatestStateRepository deviceLatestStateRepository;
    @Mock
    private DeviceRepository deviceRepository;
    @Mock
    private HomeRepository homeRepository;
    @Mock
    private SecurityAlertRepository securityAlertRepository;

    private RealTimeWsKafkaConsumer wsConsumer;
    private StateSyncKafkaConsumer stateConsumer;
    private DeviceMetaCacheService.DeviceStreamMeta meta;

    @BeforeEach
    void setUp() {
        JsonMapper jsonMapper = JsonMapper.builder().build();
        SmarthomeProperties properties = new SmarthomeProperties();
        properties.getWebsocket().setMaxLiveEventAgeMs(60_000L);

        wsConsumer = new RealTimeWsKafkaConsumer(jsonMapper, deviceMetaCacheService, broadcastPublisher, properties);
        stateConsumer = new StateSyncKafkaConsumer(
                jsonMapper,
                deviceMetaCacheService,
                deviceLatestStateRepository,
                deviceRepository,
                homeRepository,
                securityAlertRepository
        );
        meta = new DeviceMetaCacheService.DeviceStreamMeta("dev-1", 10L, 2L, "tb-uuid-1", "SN-001");
    }

    @Test
    void telemetry_FreshEvent_BroadcastsAndUpdatesLatestStateWithoutBatchInsert() {
        long nowMs = Instant.now().toEpochMilli();
        String json = """
                {
                  "schema_version": 1,
                  "event_id": "evt-1",
                  "msg_type": "POST_TELEMETRY_REQUEST",
                  "tb_device_id": "tb-uuid-1",
                  "tb_device_name": "SN-001",
                  "ts": %d,
                  "values": {"temperature_c": 28.5}
                }
                """.formatted(nowMs);
        when(deviceMetaCacheService.resolve("tb-uuid-1", "SN-001")).thenReturn(Optional.of(meta));

        wsConsumer.onTelemetry(json);
        stateConsumer.onTelemetry(json);

        ArgumentCaptor<TelemetryStreamMessage> wsCap = ArgumentCaptor.forClass(TelemetryStreamMessage.class);
        verify(broadcastPublisher).publishTelemetry(wsCap.capture());
        assertEquals(10L, wsCap.getValue().homeId());
        assertEquals("dev-1", wsCap.getValue().deviceId());
        assertEquals(28.5, wsCap.getValue().values().get("temperature_c"));

        verify(deviceLatestStateRepository).upsertLatestState(eq("dev-1"), any(), eq(Instant.ofEpochMilli(nowMs)), any());
        verify(deviceRepository).updateLastSeenAtIfNewer(eq("dev-1"), eq(Instant.ofEpochMilli(nowMs)), any());
    }

    @Test
    void telemetry_StaleEvent_SkipsWsBroadcast() {
        long staleMs = Instant.now().minusSeconds(300).toEpochMilli();
        String json = """
                {
                  "tb_device_id": "tb-uuid-1",
                  "ts": %d,
                  "values": {"temperature_c": 25.0}
                }
                """.formatted(staleMs);

        wsConsumer.onTelemetry(json);
        verify(broadcastPublisher, never()).publishTelemetry(any());
    }

    @Test
    void lifecycle_DisconnectEvent_UpdatesStatusOfflineAndBroadcasts() {
        long nowMs = Instant.now().toEpochMilli();
        String json = """
                {
                  "msg_type": "DISCONNECT_EVENT",
                  "tb_device_id": "tb-uuid-1",
                  "ts": %d
                }
                """.formatted(nowMs);
        when(deviceMetaCacheService.resolve("tb-uuid-1", null)).thenReturn(Optional.of(meta));

        wsConsumer.onLifecycle(json);
        stateConsumer.onLifecycle(json);

        ArgumentCaptor<LifecycleStreamMessage> wsCap = ArgumentCaptor.forClass(LifecycleStreamMessage.class);
        verify(broadcastPublisher).publishLifecycle(wsCap.capture());
        assertEquals(ConnectionStatus.OFFLINE, wsCap.getValue().connectionStatus());
        verify(deviceRepository).updateConnectionStateIfNewer(
                eq("dev-1"), eq(ConnectionStatus.OFFLINE), eq(Instant.ofEpochMilli(nowMs)), any()
        );
    }

    @Test
    void securityAlert_WithoutAlertId_PersistsAndBroadcasts() {
        long nowMs = Instant.now().toEpochMilli();
        String json = """
                {
                  "alert_id": null,
                  "tb_device_id": "tb-uuid-1",
                  "alert_type": "INTRUSION_MOTION",
                  "severity": "CRITICAL",
                  "message": "Motion detected",
                  "raw_context": {"motion": true},
                  "ts": %d
                }
                """.formatted(nowMs);
        when(deviceMetaCacheService.resolve("tb-uuid-1", null)).thenReturn(Optional.of(meta));
        when(homeRepository.getReferenceById(10L)).thenReturn(HomeEntity.builder().id(10L).build());
        when(deviceRepository.getReferenceById("dev-1")).thenReturn(DeviceEntity.builder().id("dev-1").build());

        wsConsumer.onSecurityAlert(json);
        stateConsumer.onSecurityAlert(json);

        ArgumentCaptor<SecurityAlertStreamMessage> wsCap = ArgumentCaptor.forClass(SecurityAlertStreamMessage.class);
        verify(broadcastPublisher).publishAlert(wsCap.capture());
        assertEquals(AlertType.INTRUSION_MOTION, wsCap.getValue().alertType());
        assertEquals(AlertSeverity.CRITICAL, wsCap.getValue().severity());
        verify(securityAlertRepository).save(any(SecurityAlertEntity.class));
    }

    @Test
    void securityAlert_WithExistingAlertId_BroadcastsOnlyWithoutDuplicateInsert() {
        String json = """
                {
                  "alert_id": 42,
                  "home_id": 10,
                  "alert_type": "DEVICE_OFFLINE",
                  "severity": "WARNING",
                  "message": "Device went offline"
                }
                """;

        wsConsumer.onSecurityAlert(json);
        stateConsumer.onSecurityAlert(json);

        verify(broadcastPublisher).publishAlert(any());
        verify(securityAlertRepository, never()).save(any());
    }
}
