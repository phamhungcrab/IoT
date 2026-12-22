package vn.edu.hust.smarthome.kafka.consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.SecurityAlertEntity;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.SecurityAlertRepository;
import vn.edu.hust.smarthome.service.device.DeviceMetaCacheService;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StateSyncKafkaConsumerTest {

    @Mock
    private DeviceMetaCacheService deviceMetaCacheService;
    @Mock
    private DeviceLatestStateRepository deviceLatestStateRepository;
    @Mock
    private DeviceRepository deviceRepository;
    @Mock
    private HomeRepository homeRepository;
    @Mock
    private SecurityAlertRepository securityAlertRepository;

    private StateSyncKafkaConsumer consumer;

    @BeforeEach
    void setUp() {
        SecurityAlertEventResolver resolver = new SecurityAlertEventResolver(deviceMetaCacheService);
        consumer = new StateSyncKafkaConsumer(
                new JsonMapper(),
                deviceMetaCacheService,
                resolver,
                deviceLatestStateRepository,
                deviceRepository,
                homeRepository,
                securityAlertRepository
        );
    }

    @Test
    void onSecurityAlert_persistsThingsBoardAlarmWithUuidAlertId() {
        long nowMs = Instant.now().toEpochMilli();
        String payload = """
                {
                  "schema_version": 1,
                  "alert_id": "90a8e1cf-9bdb-4c1b-9e94-679ad67e43ce",
                  "home_id": 1,
                  "tb_device_id": "5c6daaf0-fe17-11f1-bb8c-731d22e1d669",
                  "tb_device_name": null,
                  "alert_type": "HIGH_TEMPERATURE",
                  "severity": "CRITICAL",
                  "status": "ACTIVE_UNACK",
                  "is_cleared": false,
                  "message": "Cảnh báo nhiệt độ cao bất thường: 20.9°C",
                  "raw_context": {
                    "originatorName": "node-a",
                    "status": "ACTIVE_UNACK",
                    "acknowledged": false,
                    "cleared": false
                  },
                  "ts": %d
                }
                """.formatted(nowMs);

        when(deviceMetaCacheService.resolve("5c6daaf0-fe17-11f1-bb8c-731d22e1d669", "node-a"))
                .thenReturn(Optional.of(new DeviceMetaCacheService.DeviceStreamMeta(
                        "dev-1", 1L, 2L, "5c6daaf0-fe17-11f1-bb8c-731d22e1d669", "node-a", "Node A")));
        when(homeRepository.getReferenceById(1L)).thenReturn(HomeEntity.builder().id(1L).name("Home 1").build());
        when(deviceRepository.getReferenceById("dev-1")).thenReturn(DeviceEntity.builder().id("dev-1").build());

        consumer.onSecurityAlert(payload);

        ArgumentCaptor<SecurityAlertEntity> captor = ArgumentCaptor.forClass(SecurityAlertEntity.class);
        verify(securityAlertRepository).save(captor.capture());

        SecurityAlertEntity saved = captor.getValue();
        assertEquals(AlertType.HIGH_TEMPERATURE, saved.getAlertType());
        assertEquals(AlertSeverity.CRITICAL, saved.getSeverity());
        assertEquals("Cảnh báo nhiệt độ cao bất thường: 20.9°C", saved.getMessage());
        assertFalse(saved.getAcknowledged());
    }

    @Test
    void onSecurityAlert_skipsAlreadyPersistedNumericAlertId() {
        String payload = """
                {
                  "schema_version": 1,
                  "alert_id": "123",
                  "home_id": 1,
                  "alert_type": "ALARM_TRIGGERED",
                  "severity": "WARNING"
                }
                """;

        consumer.onSecurityAlert(payload);

        verifyNoInteractions(securityAlertRepository, homeRepository, deviceRepository);
    }
}
