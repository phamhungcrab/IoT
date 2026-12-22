package vn.edu.hust.smarthome.service.fcm;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.entity.enums.AlertType;

import java.time.Duration;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class FcmAlertCooldownService {

    private static final String KEY_PREFIX = "smarthome:fcm:cooldown:";

    private final StringRedisTemplate stringRedisTemplate;
    private final SmarthomeProperties properties;

    /**
     * Attempts to acquire a per-(home, device, alertType) cooldown slot in Redis.
     * Fails open (returns true) when Redis is unavailable so critical alerts are not dropped.
     */
    public boolean tryAcquire(Long homeId, String deviceId, AlertType alertType) {
        return tryAcquire(homeId, deviceId, alertType != null ? alertType.name() : "ALARM_TRIGGERED");
    }

    /**
     * Attempts to acquire a per-(home, device, alertTypeCode) cooldown slot in Redis.
     * Using the raw normalized code avoids collisions between custom ThingsBoard alarm types.
     */
    public boolean tryAcquire(Long homeId, String deviceId, String alertTypeCode) {
        long windowSeconds = properties.getFcm().getDedupWindowSeconds();
        if (windowSeconds <= 0) {
            return true;
        }

        String deviceKey = (deviceId != null && !deviceId.isBlank()) ? deviceId : "home";
        String typeKey = (alertTypeCode != null && !alertTypeCode.isBlank())
                ? alertTypeCode.trim().toUpperCase(Locale.ROOT)
                : "ALARM_TRIGGERED";
        String key = KEY_PREFIX + homeId + ":" + deviceKey + ":" + typeKey;

        try {
            Boolean acquired = stringRedisTemplate.opsForValue()
                    .setIfAbsent(key, "1", Duration.ofSeconds(windowSeconds));
            return Boolean.TRUE.equals(acquired);
        } catch (RuntimeException ex) {
            log.warn("Redis cooldown check failed for key={} (fail-open, proceeding with FCM): {}",
                    key, ex.getMessage());
            return true;
        }
    }
}
