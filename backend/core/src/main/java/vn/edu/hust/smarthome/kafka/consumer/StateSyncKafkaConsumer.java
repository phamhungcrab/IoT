package vn.edu.hust.smarthome.kafka.consumer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.dto.stream.SecurityAlertEvent;
import vn.edu.hust.smarthome.dto.stream.TbLifecycleEvent;
import vn.edu.hust.smarthome.dto.stream.TbTelemetryEvent;
import vn.edu.hust.smarthome.entity.SecurityAlertEntity;
import vn.edu.hust.smarthome.entity.enums.ConnectionStatus;
import vn.edu.hust.smarthome.repository.DeviceLatestStateRepository;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.SecurityAlertRepository;
import vn.edu.hust.smarthome.service.DeviceMetaCacheService;

import java.time.Instant;
import java.util.HashMap;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class StateSyncKafkaConsumer {

    private final JsonMapper jsonMapper;
    private final DeviceMetaCacheService deviceMetaCacheService;
    private final DeviceLatestStateRepository deviceLatestStateRepository;
    private final DeviceRepository deviceRepository;
    private final HomeRepository homeRepository;
    private final SecurityAlertRepository securityAlertRepository;

    @KafkaListener(
            topics = "${smarthome.kafka.topics.tb-telemetry}",
            groupId = "${smarthome.kafka.consumer.state-updater-group-id}"
    )
    @Transactional
    public void onTelemetry(String rawPayload) {
        TbTelemetryEvent event = jsonMapper.readValue(rawPayload, TbTelemetryEvent.class);
        if (event.values() == null || event.values().isEmpty()) {
            return;
        }

        Optional<DeviceMetaCacheService.DeviceStreamMeta> metaOpt =
                deviceMetaCacheService.resolve(event.tbDeviceId(), event.tbDeviceName());
        if (metaOpt.isEmpty()) {
            log.debug("Skipping state sync telemetry for unknown device tbDeviceId={} tbDeviceName={}",
                    event.tbDeviceId(), event.tbDeviceName());
            return;
        }

        DeviceMetaCacheService.DeviceStreamMeta meta = metaOpt.get();
        Instant eventTs = event.ts() != null ? Instant.ofEpochMilli(event.ts()) : Instant.now();
        String telemetryJson = jsonMapper.writeValueAsString(event.values());

        // Phase 1: ONLY update device_latest_state snapshot & last_seen_at.
        // Do NOT write historical time-series rows into telemetry_records.
        deviceLatestStateRepository.upsertLatestState(meta.deviceId(), telemetryJson, eventTs, Instant.now());
        deviceRepository.updateLastSeenAtIfNewer(meta.deviceId(), eventTs, Instant.now());
    }

    @KafkaListener(
            topics = "${smarthome.kafka.topics.tb-lifecycle}",
            groupId = "${smarthome.kafka.consumer.state-updater-group-id}"
    )
    @Transactional
    public void onLifecycle(String rawPayload) {
        TbLifecycleEvent event = jsonMapper.readValue(rawPayload, TbLifecycleEvent.class);
        ConnectionStatus status = RealTimeWsKafkaConsumer.mapLifecycleStatus(event.msgType());
        if (status == null) {
            return;
        }

        Optional<DeviceMetaCacheService.DeviceStreamMeta> metaOpt =
                deviceMetaCacheService.resolve(event.tbDeviceId(), event.tbDeviceName());
        if (metaOpt.isEmpty()) {
            log.debug("Skipping lifecycle sync for unknown device tbDeviceId={} tbDeviceName={}",
                    event.tbDeviceId(), event.tbDeviceName());
            return;
        }

        Instant eventTs = event.ts() != null ? Instant.ofEpochMilli(event.ts()) : Instant.now();
        deviceRepository.updateConnectionStateIfNewer(metaOpt.get().deviceId(), status, eventTs, Instant.now());
    }

    @KafkaListener(
            topics = "${smarthome.kafka.topics.security-alerts}",
            groupId = "${smarthome.kafka.consumer.state-updater-group-id}"
    )
    @Transactional
    public void onSecurityAlert(String rawPayload) {
        SecurityAlertEvent event = jsonMapper.readValue(rawPayload, SecurityAlertEvent.class);
        if (event.alertId() != null) {
            // Already persisted by backend producer before publishing to Kafka.
            return;
        }

        Long homeId = event.homeId();
        String deviceId = null;

        if (event.tbDeviceId() != null || event.tbDeviceName() != null) {
            Optional<DeviceMetaCacheService.DeviceStreamMeta> metaOpt =
                    deviceMetaCacheService.resolve(event.tbDeviceId(), event.tbDeviceName());
            if (metaOpt.isPresent()) {
                homeId = metaOpt.get().homeId();
                deviceId = metaOpt.get().deviceId();
            }
        }

        if (homeId == null) {
            log.warn("Skipping security alert persistence without resolvable homeId: tbDeviceId={}",
                    event.tbDeviceId());
            return;
        }

        SecurityAlertEntity entity = SecurityAlertEntity.builder()
                .home(homeRepository.getReferenceById(homeId))
                .device(deviceId != null ? deviceRepository.getReferenceById(deviceId) : null)
                .alertType(RealTimeWsKafkaConsumer.parseAlertType(event.alertType()))
                .severity(RealTimeWsKafkaConsumer.parseAlertSeverity(event.severity()))
                .message(truncateMessage(event.message()))
                .rawContext(event.rawContext() != null ? new HashMap<>(event.rawContext()) : new HashMap<>())
                .acknowledged(Boolean.FALSE)
                .createdAt(event.ts() != null ? Instant.ofEpochMilli(event.ts()) : Instant.now())
                .build();

        securityAlertRepository.save(entity);
    }

    private static String truncateMessage(String message) {
        if (message == null || message.isBlank()) {
            return "Security alert triggered";
        }
        String trimmed = message.trim();
        return trimmed.length() <= 500 ? trimmed : trimmed.substring(0, 500);
    }
}
