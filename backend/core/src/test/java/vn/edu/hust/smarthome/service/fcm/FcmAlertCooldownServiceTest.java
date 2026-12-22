package vn.edu.hust.smarthome.service.fcm;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.entity.enums.AlertType;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FcmAlertCooldownServiceTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private SmarthomeProperties properties;
    private FcmAlertCooldownService cooldownService;

    @BeforeEach
    void setUp() {
        properties = new SmarthomeProperties();
        properties.getFcm().setDedupWindowSeconds(30L);
        cooldownService = new FcmAlertCooldownService(stringRedisTemplate, properties);
    }

    @Test
    void tryAcquire_returnsTrueWhenKeyIsAcquiredAndFalseWhenDuplicate() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(
                eq("smarthome:fcm:cooldown:1:dev-1:INTRUSION_MOTION"),
                eq("1"),
                eq(Duration.ofSeconds(30L))))
                .thenReturn(Boolean.TRUE)
                .thenReturn(Boolean.FALSE);

        assertTrue(cooldownService.tryAcquire(1L, "dev-1", AlertType.INTRUSION_MOTION));
        assertFalse(cooldownService.tryAcquire(1L, "dev-1", AlertType.INTRUSION_MOTION));
    }

    @Test
    void tryAcquire_failsOpenWhenRedisThrowsException() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenThrow(new RuntimeException("Redis connection refused"));

        assertTrue(cooldownService.tryAcquire(1L, "dev-1", AlertType.ALARM_TRIGGERED));
    }
}
