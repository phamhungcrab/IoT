package vn.edu.hust.smarthome.service.fcm;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.common.logging.LogMasker;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.fcm.FcmTokenResponse;
import vn.edu.hust.smarthome.dto.fcm.RegisterFcmTokenRequest;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.UserFcmTokenEntity;
import vn.edu.hust.smarthome.repository.UserFcmTokenRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.UserPrincipal;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class FcmTokenService {

    private final UserFcmTokenRepository userFcmTokenRepository;
    private final UserRepository userRepository;
    private final SmarthomeProperties properties;

    @Transactional
    public FcmTokenResponse registerOrUpdateToken(UserPrincipal currentUser, RegisterFcmTokenRequest request) {
        Instant now = Instant.now();
        String trimmedToken = request.getToken().trim();
        String deviceIdentifier = trimToNull(request.getDeviceIdentifier());
        String deviceName = trimToNull(request.getDeviceName());
        UserEntity userRef = userRepository.getReferenceById(currentUser.getId());

        if (deviceIdentifier != null) {
            List<UserFcmTokenEntity> previousTokens = userFcmTokenRepository
                    .findByUserIdAndDeviceIdentifierAndIsActiveTrue(currentUser.getId(), deviceIdentifier);
            for (UserFcmTokenEntity prev : previousTokens) {
                if (!prev.getToken().equals(trimmedToken)) {
                    prev.setIsActive(Boolean.FALSE);
                    prev.setUpdatedAt(now);
                    userFcmTokenRepository.save(prev);
                }
            }
        }

        Optional<UserFcmTokenEntity> existingOpt = userFcmTokenRepository.findByToken(trimmedToken);
        UserFcmTokenEntity saved;
        if (existingOpt.isPresent()) {
            UserFcmTokenEntity existing = existingOpt.get();
            boolean ownerChanged = !existing.getUser().getId().equals(currentUser.getId());
            existing.setUser(userRef);
            existing.setPlatform(request.getPlatform());
            existing.setDeviceIdentifier(deviceIdentifier);
            existing.setDeviceName(deviceName);
            existing.setIsActive(Boolean.TRUE);
            existing.setLastUsedAt(now);
            existing.setUpdatedAt(now);
            saved = userFcmTokenRepository.save(existing);
            if (ownerChanged) {
                log.info("Reassigned FCM token {} to userId={}", LogMasker.maskToken(trimmedToken), currentUser.getId());
            }
        } else {
            saved = userFcmTokenRepository.save(UserFcmTokenEntity.builder()
                    .user(userRef)
                    .token(trimmedToken)
                    .platform(request.getPlatform())
                    .deviceIdentifier(deviceIdentifier)
                    .deviceName(deviceName)
                    .isActive(Boolean.TRUE)
                    .lastUsedAt(now)
                    .build());
        }

        return FcmTokenResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<FcmTokenResponse> listMyActiveTokens(UserPrincipal currentUser) {
        return userFcmTokenRepository.findByUserIdAndIsActiveTrueOrderByLastUsedAtDesc(currentUser.getId())
                .stream()
                .map(FcmTokenResponse::from)
                .toList();
    }

    @Transactional
    public void unregisterToken(UserPrincipal currentUser, String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String trimmed = rawToken.trim();
        userFcmTokenRepository.findByToken(trimmed)
                .filter(entity -> entity.getUser().getId().equals(currentUser.getId()))
                .filter(entity -> Boolean.TRUE.equals(entity.getIsActive()))
                .ifPresent(entity -> {
                    entity.setIsActive(Boolean.FALSE);
                    entity.setUpdatedAt(Instant.now());
                    userFcmTokenRepository.save(entity);
                });
    }

    @Transactional
    public void unregisterTokenById(UserPrincipal currentUser, Long tokenId) {
        UserFcmTokenEntity entity = userFcmTokenRepository.findByIdAndUserId(tokenId, currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("FcmToken", "id", tokenId));
        if (Boolean.TRUE.equals(entity.getIsActive())) {
            entity.setIsActive(Boolean.FALSE);
            entity.setUpdatedAt(Instant.now());
            userFcmTokenRepository.save(entity);
        }
    }

    @Transactional
    public int deactivateAllTokensForUser(Long userId) {
        return userFcmTokenRepository.deactivateAllByUserId(userId, Instant.now());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deactivateInvalidTokens(Collection<String> invalidTokens) {
        if (invalidTokens == null || invalidTokens.isEmpty()) {
            return 0;
        }
        int updated = userFcmTokenRepository.deactivateByTokens(invalidTokens, Instant.now());
        log.info("Deactivated {} invalid/unregistered FCM token(s)", updated);
        return updated;
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanupStaleInactiveTokens() {
        int retentionDays = Math.max(1, properties.getFcm().getInactiveRetentionDays());
        Instant cutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
        int deleted = userFcmTokenRepository.deleteInactiveOlderThan(cutoff);
        if (deleted > 0) {
            log.info("Cleaned up {} inactive FCM token(s) older than {} days", deleted, retentionDays);
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
