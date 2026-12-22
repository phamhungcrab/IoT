package vn.edu.hust.smarthome.service.fcm;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.edu.hust.smarthome.common.i18n.I18nMessages;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.entity.enums.AlertType;
import vn.edu.hust.smarthome.kafka.consumer.SecurityAlert;
import vn.edu.hust.smarthome.repository.HomeRepository;
import vn.edu.hust.smarthome.repository.UserFcmTokenRepository;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class FcmAlertDispatchService {

    // Giới hạn 500 token 1 lô tại google bắt
    private static final int FCM_HARD_BATCH_LIMIT = 500;

    private final SmarthomeProperties properties;
    private final FcmAlertCooldownService cooldownService;
    private final UserFcmTokenRepository userFcmTokenRepository;
    private final HomeRepository homeRepository;
    private final FcmPushClient fcmPushClient;
    private final FcmTokenService fcmTokenService;

    public void dispatch(SecurityAlert alert) {
        // Lấy cấu hình fcm
        SmarthomeProperties.Fcm fcmConfig = properties.getFcm();
        Set<AlertSeverity> enabledSeverities = fcmConfig.getEnabledSeverities();

        if (enabledSeverities != null && !enabledSeverities.isEmpty() && !enabledSeverities.contains(alert.severity())) {
            log.debug("Skipping FCM alert homeId={} alertType={} severity={} is get disabled by config",
                    alert.homeId(), alert.alertType(), alert.severity());
            return;
        }

        if (alert.cleared()) {
            log.debug("Skipping FCM alert homeId={} alertType={} status={} (alarm is cleared)",
                    alert.homeId(), alert.alertTypeCode(), alert.status());
            return;
        }

        if (alert.acknowledged()) {
            log.debug("Skipping FCM alert homeId={} alertType={} status={} (alarm already acknowledged)",
                    alert.homeId(), alert.alertTypeCode(), alert.status());
            return;
        }

        if (!cooldownService.tryAcquire(alert.homeId(), alert.deviceId(), alert.alertTypeCode())) {
            log.debug("Skipping FCM alert homeId={} deviceId={} alertType={} (within cooldown window)",
                    alert.homeId(), alert.deviceId(), alert.alertTypeCode());
            return;
        }

        // Tìm các fcm token ứng với home id đó
        List<String> tokens = userFcmTokenRepository.findActiveTokensByHomeId(alert.homeId());
        if (tokens == null || tokens.isEmpty()) {
            log.debug("No active FCM tokens found for homeId={} — skipping push", alert.homeId());
            return;
        }

        String homeName = homeRepository.findById(alert.homeId())
                .map(HomeEntity::getName)
                .orElse("SmartHome");

        String title = formatTitle(alert.alertType(), homeName);
        String body = formatBody(alert.deviceName(), alert.message());

        FcmAlertPayload payload = new FcmAlertPayload(
                alert.alertId(),
                alert.homeId(),
                homeName,
                alert.deviceId(),
                alert.deviceName(),
                alert.alertType(),
                alert.alertTypeCode(),
                alert.severity(),
                alert.status(),
                alert.cleared(),
                title,
                body,
                alert.message(),
                alert.createdAt()
        );

        int batchSize = fcmConfig.getMulticastBatchSize();
        int totalSuccess = 0;
        int totalPermanentFailures = 0;
        Set<String> allInvalidTokens = new LinkedHashSet<>();
        List<String> retryableTokens = new ArrayList<>();

        for (List<String> batch : partition(tokens, batchSize)) {
            FcmBatchResult result = fcmPushClient.sendMulticast(payload, batch);
            totalSuccess += result.successCount();
            allInvalidTokens.addAll(result.invalidTokens());
            retryableTokens.addAll(result.retryableTokens());
            totalPermanentFailures += result.permanentFailedTokens().size();
        }

        int maxRetries = Math.max(0, fcmConfig.getTransientMaxRetries());
        long baseBackoffMs = Math.max(0L, fcmConfig.getTransientRetryBackoffMs());

        for (int attempt = 1; attempt <= maxRetries && !retryableTokens.isEmpty(); attempt++) {
            sleepBackoff(baseBackoffMs * attempt);
            List<String> toRetry = List.copyOf(retryableTokens);
            retryableTokens = new ArrayList<>();

            for (List<String> batch : partition(toRetry, batchSize)) {
                FcmBatchResult retryResult = fcmPushClient.sendMulticast(payload, batch);
                totalSuccess += retryResult.successCount();
                allInvalidTokens.addAll(retryResult.invalidTokens());
                retryableTokens.addAll(retryResult.retryableTokens());
                totalPermanentFailures += retryResult.permanentFailedTokens().size();
            }
        }

        int deactivatedCount = 0;
        if (!allInvalidTokens.isEmpty()) {
            try {
                deactivatedCount = fcmTokenService.deactivateInvalidTokens(allInvalidTokens);
            } catch (RuntimeException ex) {
                log.warn("Failed to deactivate {} invalid FCM token(s): {}",
                        allInvalidTokens.size(), ex.getMessage());
            }
        }

        int remainingFailed = totalPermanentFailures + retryableTokens.size();
        log.info("Dispatched FCM security alert homeId={} deviceId={} alertType={} severity={} status={} "
                        + "targetTokens={} success={} deactivated={} failed={}",
                alert.homeId(), alert.deviceId(), alert.alertTypeCode(), alert.severity(), alert.status(),
                tokens.size(), totalSuccess, deactivatedCount, remainingFailed);
    }

    private static String formatTitle(AlertType alertType, String homeName) {
        String key = switch (alertType) {
            case INTRUSION_MOTION -> "fcm.alert.title.intrusion_motion";
            case ALARM_TRIGGERED -> "fcm.alert.title.alarm_triggered";
            case DEVICE_OFFLINE -> "fcm.alert.title.device_offline";
            case HIGH_TEMPERATURE -> "fcm.alert.title.high_temperature";
            case LOW_TEMPERATURE -> "fcm.alert.title.low_temperature";
            case HIGH_HUMIDITY -> "fcm.alert.title.high_humidity";
            case LOW_HUMIDITY -> "fcm.alert.title.low_humidity";
            case HIGH_LIGHT -> "fcm.alert.title.high_light";
            case LOW_LIGHT -> "fcm.alert.title.low_light";
        };
        return I18nMessages.msg(key) + " · " + homeName;
    }

    private static String formatBody(String deviceName, String message) {
        if (deviceName != null && !deviceName.isBlank()) {
            return "[" + deviceName + "] " + message;
        }
        return message;
    }

    private static List<List<String>> partition(List<String> items, int batchSize) {
        List<List<String>> batches = new ArrayList<>();
        for (int i = 0; i < items.size(); i += batchSize) {
            batches.add(items.subList(i, Math.min(i + batchSize, items.size())));
        }
        return batches;
    }

    private static void sleepBackoff(long delayMs) {
        if (delayMs <= 0) {
            return;
        }
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
