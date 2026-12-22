package vn.edu.hust.smarthome.kafka.consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;
import vn.edu.hust.smarthome.service.device.DeviceMetaCacheService;
import vn.edu.hust.smarthome.service.fcm.FcmAlertDispatchService;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FcmAlertKafkaConsumerTest {

    @Mock
    private DeviceMetaCacheService deviceMetaCacheService;
    @Mock
    private FcmAlertDispatchService fcmAlertDispatchService;

    private SmarthomeProperties properties;
    private FcmAlertKafkaConsumer consumer;

    @BeforeEach
    void setUp() {
        properties = new SmarthomeProperties();
        properties.getFcm().setMaxEventAgeMs(300_000L);
        SecurityAlertEventResolver resolver = new SecurityAlertEventResolver(deviceMetaCacheService);
        consumer = new FcmAlertKafkaConsumer(new JsonMapper(), resolver, fcmAlertDispatchService, properties);
    }

    @Test
    void onSecurityAlert_resolvesDeviceAndDispatchesFreshAlert() {
        long nowMs = Instant.now().toEpochMilli();
        String payload = """
                {
                  "schema_version": 1,
                  "alert_id": null,
                  "home_id": null,
                  "tb_device_id": "tb-uuid-1",
                  "tb_device_name": "SN-SEC-001",
                  "alert_type": "INTRUSION_MOTION",
                  "severity": "MAJOR",
                  "message": "Motion detected",
                  "raw_context": { "motion_detected": true },
                  "ts": %d
                }
                """.formatted(nowMs);

        when(deviceMetaCacheService.resolve("tb-uuid-1", "SN-SEC-001"))
                .thenReturn(Optional.of(new DeviceMetaCacheService.DeviceStreamMeta(
                        "dev-uuid-1", 42L, 3L, "tb-uuid-1", "SN-SEC-001", "Cảm biến cửa")));

        consumer.onSecurityAlert(payload);

        ArgumentCaptor<SecurityAlert> captor = ArgumentCaptor.forClass(SecurityAlert.class);
        verify(fcmAlertDispatchService).dispatch(captor.capture());

        SecurityAlert alert = captor.getValue();
        assertEquals(42L, alert.homeId());
        assertEquals("dev-uuid-1", alert.deviceId());
        assertEquals("Cảm biến cửa", alert.deviceName());
        assertEquals(AlertType.INTRUSION_MOTION, alert.alertType());
        assertEquals("INTRUSION_MOTION", alert.alertTypeCode());
        assertEquals(AlertSeverity.CRITICAL, alert.severity());
        assertEquals("Motion detected", alert.message());
    }

    @Test
    void onSecurityAlert_parsesRealThingsBoardAlarmPayloadWithUuidAndOriginatorFallback() {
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
                    "id": {
                      "entityType": "ALARM",
                      "id": "90a8e1cf-9bdb-4c1b-9e94-679ad67e43ce"
                    },
                    "createdTime": %d,
                    "tenantId": {
                      "entityType": "TENANT",
                      "id": "d7d4b0a0-fbc7-11f1-ab6a-e5fb0823deff"
                    },
                    "customerId": null,
                    "type": "HIGH_TEMPERATURE",
                    "originator": {
                      "entityType": "DEVICE",
                      "id": "5c6daaf0-fe17-11f1-bb8c-731d22e1d669"
                    },
                    "severity": "CRITICAL",
                    "acknowledged": false,
                    "cleared": false,
                    "assigneeId": null,
                    "startTs": %d,
                    "endTs": %d,
                    "ackTs": 0,
                    "clearTs": 0,
                    "assignTs": 0,
                    "details": {
                      "data": "Cảnh báo nhiệt độ cao bất thường: 20.9°C"
                    },
                    "propagate": false,
                    "propagateToOwner": false,
                    "propagateToTenant": false,
                    "propagateRelationTypes": [],
                    "originatorName": "node-a",
                    "originatorLabel": "node-a",
                    "originatorDisplayName": "node-a",
                    "assignee": null,
                    "name": "HIGH_TEMPERATURE",
                    "status": "ACTIVE_UNACK"
                  },
                  "ts": %d
                }
                """.formatted(nowMs, nowMs, nowMs, nowMs);

        when(deviceMetaCacheService.resolve("5c6daaf0-fe17-11f1-bb8c-731d22e1d669", "node-a"))
                .thenReturn(Optional.empty());

        consumer.onSecurityAlert(payload);

        ArgumentCaptor<SecurityAlert> captor = ArgumentCaptor.forClass(SecurityAlert.class);
        verify(fcmAlertDispatchService).dispatch(captor.capture());

        SecurityAlert alert = captor.getValue();
        assertEquals("90a8e1cf-9bdb-4c1b-9e94-679ad67e43ce", alert.alertId());
        assertEquals(1L, alert.homeId());
        assertEquals("node-a", alert.deviceName());
        assertEquals(AlertType.HIGH_TEMPERATURE, alert.alertType());
        assertEquals("HIGH_TEMPERATURE", alert.alertTypeCode());
        assertEquals(AlertSeverity.CRITICAL, alert.severity());
        assertEquals("ACTIVE_UNACK", alert.status());
        assertFalse(alert.cleared());
        assertFalse(alert.acknowledged());
        assertEquals("Cảnh báo nhiệt độ cao bất thường: 20.9°C", alert.message());
    }

    @Test
    void onSecurityAlert_marksClearedAndAcknowledgedFromTopLevelAndContext() {
        long nowMs = Instant.now().toEpochMilli();
        String payload = """
                {
                  "schema_version": 1,
                  "alert_id": "90a8e1cf-9bdb-4c1b-9e94-679ad67e43ce",
                  "home_id": 1,
                  "alert_type": "HIGH_TEMPERATURE",
                  "severity": "CRITICAL",
                  "status": "CLEARED_ACK",
                  "is_cleared": true,
                  "ts": %d
                }
                """.formatted(nowMs);

        consumer.onSecurityAlert(payload);

        ArgumentCaptor<SecurityAlert> captor = ArgumentCaptor.forClass(SecurityAlert.class);
        verify(fcmAlertDispatchService).dispatch(captor.capture());
        assertTrue(captor.getValue().cleared());
        assertTrue(captor.getValue().acknowledged());
        assertEquals("CLEARED_ACK", captor.getValue().status());
    }

    @Test
    void onSecurityAlert_skipsStaleAlertEvent() {
        long staleTs = Instant.now().minusSeconds(600).toEpochMilli();
        String payload = """
                {
                  "schema_version": 1,
                  "tb_device_id": "tb-uuid-1",
                  "alert_type": "ALARM_TRIGGERED",
                  "severity": "CRITICAL",
                  "ts": %d
                }
                """.formatted(staleTs);

        consumer.onSecurityAlert(payload);

        verifyNoInteractions(deviceMetaCacheService, fcmAlertDispatchService);
    }

    @Test
    void onSecurityAlert_skipsWhenHomeIdUnresolvable() {
        long nowMs = Instant.now().toEpochMilli();
        String payload = """
                {
                  "schema_version": 1,
                  "tb_device_id": "unknown-tb",
                  "alert_type": "ALARM_TRIGGERED",
                  "severity": "CRITICAL",
                  "ts": %d
                }
                """.formatted(nowMs);

        when(deviceMetaCacheService.resolve("unknown-tb", null)).thenReturn(Optional.empty());

        consumer.onSecurityAlert(payload);

        verifyNoInteractions(fcmAlertDispatchService);
    }
}
