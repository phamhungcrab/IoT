package vn.edu.hust.smarthome.service.fcm;

import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.Aps;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;
import vn.edu.hust.smarthome.common.logging.LogMasker;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.entity.enums.AlertSeverity;
import vn.edu.hust.smarthome.exception.FcmTransientDispatchException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnBean(FirebaseMessaging.class)
public class FirebaseFcmPushClient implements FcmPushClient {

    private static final String EVENT_TYPE_SECURITY_ALERT = "SECURITY_ALERT";
    private static final String CLICK_ACTION_SECURITY_ALERT = "OPEN_SECURITY_ALERT";

    private final FirebaseMessaging firebaseMessaging;
    private final SmarthomeProperties properties;

    @Override
    public FcmBatchResult sendMulticast(FcmAlertPayload payload, List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return FcmBatchResult.empty();
        }

        MulticastMessage message = buildMessage(payload, tokens);
        BatchResponse batchResponse;
        try {
            batchResponse = firebaseMessaging.sendEachForMulticast(message);
        } catch (FirebaseMessagingException ex) {
            MessagingErrorCode code = ex.getMessagingErrorCode();
            if (isRetryableError(code) || code == null) {
                throw new FcmTransientDispatchException(
                        "Transient FCM batch dispatch failure for homeId=" + payload.homeId() + " alertType=" + payload.alertType() + " code=" + code,
                        ex);
            }
            log.error("Permanent FCM batch dispatch failure for homeId={} alertType={} code={}: {}",
                    payload.homeId(), payload.alertType(), code, ex.getMessage());
            return new FcmBatchResult(0, List.of(), List.of(), List.copyOf(tokens));
        }

        return classifyResponses(batchResponse.getResponses(), tokens, payload);
    }

    private MulticastMessage buildMessage(FcmAlertPayload payload, List<String> tokens) {
        SmarthomeProperties.Fcm fcmConfig = properties.getFcm();
        int ttlSeconds = Math.max(1, fcmConfig.getTtlSeconds());
        String deviceKey = payload.deviceId() != null && !payload.deviceId().isBlank() ? payload.deviceId() : "home";
        String typeCode = payload.alertTypeCode() != null && !payload.alertTypeCode().isBlank()
                ? payload.alertTypeCode()
                : payload.alertType().name();
        String tag = "alert_" + payload.homeId() + "_" + deviceKey + "_" + typeCode;

        String channelId = payload.severity() == AlertSeverity.CRITICAL
                ? fcmConfig.getAndroidChannelCritical()
                : fcmConfig.getAndroidChannelDefault();

        AndroidNotification.Priority notificationPriority = switch (payload.severity()) {
            case CRITICAL -> AndroidNotification.Priority.MAX;
            case WARNING -> AndroidNotification.Priority.HIGH;
            case INFO -> AndroidNotification.Priority.DEFAULT;
        };

        AndroidConfig androidConfig = AndroidConfig.builder()
                .setPriority(AndroidConfig.Priority.HIGH)
                .setTtl(ttlSeconds * 1000L)
                .setNotification(AndroidNotification.builder()
                        .setChannelId(channelId)
                        .setSound("default")
                        .setTag(tag)
                        .setPriority(notificationPriority)
                        .setClickAction(CLICK_ACTION_SECURITY_ALERT)
                        .build())
                .build();

        Aps.Builder apsBuilder = Aps.builder()
                .setSound("default");
        if (payload.severity() == AlertSeverity.CRITICAL) {
            apsBuilder.putCustomData("interruption-level", "time-sensitive");
        }

        String apnsPriority = payload.severity() == AlertSeverity.INFO ? "5" : "10";
        long apnsExpiration = Instant.now().getEpochSecond() + ttlSeconds;
        ApnsConfig apnsConfig = ApnsConfig.builder()
                .putHeader("apns-priority", apnsPriority)
                .putHeader("apns-expiration", Long.toString(apnsExpiration))
                .setAps(apsBuilder.build())
                .build();

        Map<String, String> data = new LinkedHashMap<>();
        data.put("event_type", EVENT_TYPE_SECURITY_ALERT);
        data.put("alert_id", safeString(payload.alertId()));
        data.put("home_id", payload.homeId() != null ? Long.toString(payload.homeId()) : "");
        data.put("home_name", safeString(payload.homeName()));
        data.put("device_id", safeString(payload.deviceId()));
        data.put("device_name", safeString(payload.deviceName()));
        data.put("alert_type", typeCode);
        data.put("severity", payload.severity().name());
        data.put("status", safeString(payload.status()));
        data.put("is_cleared", Boolean.toString(payload.cleared()));
        data.put("message", safeString(payload.rawMessage()));
        data.put("created_at", payload.createdAt() != null ? payload.createdAt().toString() : Instant.now().toString());

        return MulticastMessage.builder()
                .addAllTokens(tokens)
                .setNotification(Notification.builder()
                        .setTitle(payload.title())
                        .setBody(payload.body())
                        .build())
                .putAllData(data)
                .setAndroidConfig(androidConfig)
                .setApnsConfig(apnsConfig)
                .build();
    }

    private FcmBatchResult classifyResponses(List<SendResponse> responses, List<String> tokens, FcmAlertPayload payload) {
        int successCount = 0;
        List<String> invalidTokens = new ArrayList<>();
        List<String> retryableTokens = new ArrayList<>();
        List<String> permanentFailedTokens = new ArrayList<>();

        for (int i = 0; i < responses.size(); i++) {
            SendResponse response = responses.get(i);
            String token = tokens.get(i);
            if (response.isSuccessful()) {
                successCount++;
                continue;
            }

            FirebaseMessagingException ex = response.getException();
            MessagingErrorCode code = ex != null ? ex.getMessagingErrorCode() : null;
            if (isInvalidTokenError(code)) {
                invalidTokens.add(token);
            } else if (isRetryableError(code)) {
                retryableTokens.add(token);
            } else {
                permanentFailedTokens.add(token);
                log.error("Permanent FCM send error for homeId={} token={} code={}: {}",
                        payload.homeId(), LogMasker.maskToken(token), code, ex != null ? ex.getMessage() : "unknown");
            }
        }

        return new FcmBatchResult(successCount, invalidTokens, retryableTokens, permanentFailedTokens);
    }

    private static boolean isInvalidTokenError(MessagingErrorCode code) {
        return code == MessagingErrorCode.UNREGISTERED
                || code == MessagingErrorCode.INVALID_ARGUMENT
                || code == MessagingErrorCode.SENDER_ID_MISMATCH;
    }

    private static boolean isRetryableError(MessagingErrorCode code) {
        return code == MessagingErrorCode.UNAVAILABLE
                || code == MessagingErrorCode.INTERNAL
                || code == MessagingErrorCode.QUOTA_EXCEEDED;
    }

    private static String safeString(String value) {
        return value != null ? value : "";
    }
}
