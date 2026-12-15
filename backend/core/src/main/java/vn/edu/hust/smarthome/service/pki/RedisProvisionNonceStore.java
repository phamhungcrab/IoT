package vn.edu.hust.smarthome.service.pki;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.exception.ForbiddenException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;

/**
 * Atomic one-time nonce store backed by Redis GETDEL with TTL expiry.
 */
@Component
@RequiredArgsConstructor
public class RedisProvisionNonceStore implements ProvisionNonceStore {

    private static final String KEY_PREFIX = "provision:x509:nonce:";

    private final StringRedisTemplate redisTemplate;
    private final SmarthomeProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String issueNonce(String serialNumber, Long userId, Long homeId) {
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        String nonce = HexFormat.of().formatHex(randomBytes);

        long ttlSeconds = Math.max(30L, properties.getPki().getChallengeTtlSeconds());
        String key = buildKey(serialNumber);
        String value = nonce + ":" + userId + ":" + homeId;
        redisTemplate.opsForValue().set(key, value, Duration.ofSeconds(ttlSeconds));
        return nonce;
    }

    @Override
    public void consumeAndVerify(String serialNumber, String providedNonce, Long expectedUserId, Long expectedHomeId) {
        if (providedNonce == null || providedNonce.isBlank()) {
            throw new BadRequestException("pki.error.nonce_expired_or_missing");
        }

        String stored = redisTemplate.opsForValue().getAndDelete(buildKey(serialNumber));
        if (stored == null || stored.isBlank()) {
            throw new BadRequestException("pki.error.nonce_expired_or_missing");
        }

        String[] parts = stored.split(":", 3);
        if (parts.length != 3) {
            throw new BadRequestException("pki.error.nonce_expired_or_missing");
        }

        String storedNonce = parts[0]; // Nonce
        String storedUserId = parts[1]; //Stored_id
        String storedHomeId = parts[2]; //Home_id

        boolean nonceMatched = MessageDigest.isEqual(
                storedNonce.getBytes(StandardCharsets.UTF_8),
                providedNonce.trim().getBytes(StandardCharsets.UTF_8)
        );
        boolean actorMatched = storedUserId.equals(String.valueOf(expectedUserId))
                && storedHomeId.equals(String.valueOf(expectedHomeId));

        if (!nonceMatched || !actorMatched) {
            throw new ForbiddenException("pki.error.nonce_mismatch");
        }
    }

    private String buildKey(String serialNumber) {
        return KEY_PREFIX + serialNumber;
    }
}
