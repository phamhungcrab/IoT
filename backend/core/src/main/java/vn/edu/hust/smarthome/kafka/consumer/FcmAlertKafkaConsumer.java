package vn.edu.hust.smarthome.kafka.consumer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.stream.SecurityAlertEvent;
import vn.edu.hust.smarthome.service.fcm.FcmAlertDispatchService;

import java.time.Instant;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "smarthome.fcm", name = "enabled", havingValue = "true")
public class FcmAlertKafkaConsumer {

    private final JsonMapper jsonMapper;
    private final SecurityAlertEventResolver securityAlertEventResolver;
    private final FcmAlertDispatchService fcmAlertDispatchService;
    private final SmarthomeProperties properties;

    @KafkaListener(
            topics = "${smarthome.kafka.topics.security-alerts}",
            groupId = "${smarthome.kafka.consumer.fcm-notifier-group-id}",
            properties = {"auto.offset.reset=latest"}
    )
    public void onSecurityAlert(String rawPayload) {
        SecurityAlertEvent event = jsonMapper.readValue(rawPayload, SecurityAlertEvent.class);

        Instant eventTs = SecurityAlertEventResolver.resolveEventTimestamp(event);

        long ageMs = Instant.now().toEpochMilli() - eventTs.toEpochMilli();
        long maxAgeMs = properties.getFcm().getMaxEventAgeMs();
        if (maxAgeMs > 0 && ageMs > maxAgeMs) {
            log.debug("Skipping stale FCM alert event tbDeviceId={} ageMs={} maxAgeMs={}",
                    event.tbDeviceId(), ageMs, maxAgeMs);
            return;
        }

        Optional<SecurityAlert> resolvedOpt = securityAlertEventResolver.resolve(event);
        if (resolvedOpt.isEmpty()) {
            log.warn("Ignoring FCM alert without resolvable homeId: tbDeviceId={}", event.tbDeviceId());
            return;
        }

        fcmAlertDispatchService.dispatch(resolvedOpt.get());
    }
}
