package vn.edu.hust.smarthome.kafka.consumer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.stream.LifecycleStreamMessage;
import vn.edu.hust.smarthome.dto.stream.SecurityAlertEvent;
import vn.edu.hust.smarthome.dto.stream.SecurityAlertStreamMessage;
import vn.edu.hust.smarthome.dto.stream.TbLifecycleEvent;
import vn.edu.hust.smarthome.dto.stream.TbTelemetryEvent;
import vn.edu.hust.smarthome.dto.stream.TelemetryStreamMessage;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.kafka.publisher.StreamBroadcastPublisher;
import vn.edu.hust.smarthome.service.device.DeviceMetaCacheService;

import java.time.Instant;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RealTimeWsKafkaConsumer {

    private final JsonMapper jsonMapper;
    private final DeviceMetaCacheService deviceMetaCacheService;
    private final SecurityAlertEventResolver securityAlertEventResolver;
    private final StreamBroadcastPublisher broadcastPublisher;
    private final SmarthomeProperties properties;

    @KafkaListener(
            topics = "${smarthome.kafka.topics.tb-telemetry}",
            groupId = "${smarthome.kafka.consumer.ws-broadcaster-group-id}",
            properties = {"auto.offset.reset=latest"}
    )
    public void onTelemetry(String rawPayload) {
        TbTelemetryEvent event = jsonMapper.readValue(rawPayload, TbTelemetryEvent.class);
        if (event.values() == null || event.values().isEmpty()) {
            return;
        }

        Instant eventTs = event.ts() != null ? Instant.ofEpochMilli(event.ts()) : Instant.now();
        long ageMs = Instant.now().toEpochMilli() - eventTs.toEpochMilli();
        long maxAgeMs = properties.getWebsocket().getMaxLiveEventAgeMs();
        if (maxAgeMs > 0 && ageMs > maxAgeMs) {
            log.debug("Skipping stale live telemetry event for tbDeviceId={} (ageMs={})", event.tbDeviceId(), ageMs);
            return;
        }

        Optional<DeviceMetaCacheService.DeviceStreamMeta> metaOpt =
                deviceMetaCacheService.resolve(event.tbDeviceId(), event.tbDeviceName());
        if (metaOpt.isEmpty()) {
            log.debug("Ignoring telemetry for unknown device tbDeviceId={} tbDeviceName={}",
                    event.tbDeviceId(), event.tbDeviceName());
            return;
        }

        DeviceMetaCacheService.DeviceStreamMeta meta = metaOpt.get();
        broadcastPublisher.publishTelemetry(new TelemetryStreamMessage(
                TelemetryStreamMessage.EVENT_TYPE,
                meta.homeId(),
                meta.roomId(),
                meta.deviceId(),
                meta.tbDeviceId(),
                eventTs,
                event.values()
        ));
    }

    @KafkaListener(
            topics = "${smarthome.kafka.topics.tb-lifecycle}",
            groupId = "${smarthome.kafka.consumer.ws-broadcaster-group-id}",
            properties = {"auto.offset.reset=latest"}
    )
    public void onLifecycle(String rawPayload) {
        TbLifecycleEvent event = jsonMapper.readValue(rawPayload, TbLifecycleEvent.class);
        ConnectionStatus status = mapLifecycleStatus(event.msgType());
        if (status == null) {
            log.debug("Ignoring unsupported lifecycle msgType={}", event.msgType());
            return;
        }

        Optional<DeviceMetaCacheService.DeviceStreamMeta> metaOpt =
                deviceMetaCacheService.resolve(event.tbDeviceId(), event.tbDeviceName());
        if (metaOpt.isEmpty()) {
            log.debug("Ignoring lifecycle event for unknown device tbDeviceId={} tbDeviceName={}",
                    event.tbDeviceId(), event.tbDeviceName());
            return;
        }

        Instant eventTs = event.ts() != null ? Instant.ofEpochMilli(event.ts()) : Instant.now();
        DeviceMetaCacheService.DeviceStreamMeta meta = metaOpt.get();
        broadcastPublisher.publishLifecycle(new LifecycleStreamMessage(
                LifecycleStreamMessage.EVENT_TYPE,
                meta.homeId(),
                meta.roomId(),
                meta.deviceId(),
                meta.tbDeviceId(),
                status,
                eventTs,
                eventTs
        ));
    }

    @KafkaListener(
            topics = "${smarthome.kafka.topics.security-alerts}",
            groupId = "${smarthome.kafka.consumer.ws-broadcaster-group-id}",
            properties = {"auto.offset.reset=latest"}
    )
    public void onSecurityAlert(String rawPayload) {
        SecurityAlertEvent event = jsonMapper.readValue(rawPayload, SecurityAlertEvent.class);
        Optional<SecurityAlert> resolvedOpt = securityAlertEventResolver.resolve(event);
        if (resolvedOpt.isEmpty()) {
            log.warn("Ignoring security alert without resolvable homeId: tbDeviceId={}", event.tbDeviceId());
            return;
        }

        SecurityAlert resolved = resolvedOpt.get();
        broadcastPublisher.publishAlert(new SecurityAlertStreamMessage(
                SecurityAlertStreamMessage.EVENT_TYPE,
                resolved.alertId(),
                resolved.homeId(),
                resolved.deviceId(),
                resolved.alertType(),
                resolved.severity(),
                resolved.status(),
                resolved.cleared(),
                resolved.message(),
                resolved.rawContext(),
                resolved.createdAt()
        ));
    }

    static ConnectionStatus mapLifecycleStatus(String msgType) {
        if (msgType == null) {
            return null;
        }
        return switch (msgType.trim().toUpperCase()) {
            case "CONNECT_EVENT", "ACTIVITY_EVENT" -> ConnectionStatus.ONLINE;
            case "DISCONNECT_EVENT", "INACTIVITY_EVENT" -> ConnectionStatus.OFFLINE;
            default -> null;
        };
    }

    static AlertType parseAlertType(String raw) {
        if (raw == null || raw.isBlank()) {
            return AlertType.ALARM_TRIGGERED;
        }
        try {
            return AlertType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return AlertType.ALARM_TRIGGERED;
        }
    }

    static AlertSeverity parseAlertSeverity(String raw) {
        if (raw == null || raw.isBlank()) {
            return AlertSeverity.WARNING;
        }
        return switch (raw.trim().toUpperCase()) {
            case "CRITICAL", "MAJOR" -> AlertSeverity.CRITICAL;
            case "WARNING", "MINOR" -> AlertSeverity.WARNING;
            case "INFO", "INDETERMINATE" -> AlertSeverity.INFO;
            default -> AlertSeverity.WARNING;
        };
    }
}
