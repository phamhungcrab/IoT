package vn.edu.hust.smarthome.utils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class RedisCacheResolver {

    private final StringRedisTemplate stringRedisTemplate;
    private final JsonMapper jsonMapper;

    public <T> T readCache(String key, Class<T> type) {
        if (key == null || key.isBlank() || type == null) {
            return null;
        }
        try {
            String raw = stringRedisTemplate.opsForValue().get(key);
            if (raw == null || raw.isBlank()) {
                return null;
            }
            return jsonMapper.readValue(raw, type);
        } catch (Exception ex) {
            log.debug("Redis cache read failed for key={}: {}", key, ex.getMessage());
            return null;
        }
    }

    public <T> T readCache(String key, TypeReference<T> typeRef) {
        if (key == null || key.isBlank() || typeRef == null) {
            return null;
        }
        try {
            String raw = stringRedisTemplate.opsForValue().get(key);
            if (raw == null || raw.isBlank()) {
                return null;
            }
            return jsonMapper.readValue(raw, typeRef);
        } catch (Exception ex) {
            log.debug("Redis cache read failed for key={}: {}", key, ex.getMessage());
            return null;
        }
    }

    public void writeCache(String key, Object value, Duration ttl) {
        if (key == null || key.isBlank() || value == null || ttl == null || ttl.isZero() || ttl.isNegative()) {
            return;
        }
        try {
            stringRedisTemplate.opsForValue().set(key, jsonMapper.writeValueAsString(value), ttl);
        } catch (Exception ex) {
            log.debug("Redis cache write failed for key={}: {}", key, ex.getMessage());
        }
    }

    public void deleteCache(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        try {
            stringRedisTemplate.delete(key);
        } catch (Exception ex) {
            log.debug("Redis cache delete failed for key={}: {}", key, ex.getMessage());
        }
    }

    public void deleteCaches(Collection<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        List<String> validKeys = keys.stream()
                .filter(k -> k != null && !k.isBlank())
                .toList();
        if (validKeys.isEmpty()) {
            return;
        }
        try {
            stringRedisTemplate.delete(validKeys);
        } catch (Exception ex) {
            log.debug("Redis cache batch delete failed for {} keys: {}", validKeys.size(), ex.getMessage());
        }
    }

}
