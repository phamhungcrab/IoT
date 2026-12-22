package vn.edu.hust.smarthome.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hust.smarthome.entity.UserFcmTokenEntity;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserFcmTokenRepository extends JpaRepository<UserFcmTokenEntity, Long> {

    Optional<UserFcmTokenEntity> findByToken(String token);

    List<UserFcmTokenEntity> findByUserIdAndDeviceIdentifierAndIsActiveTrue(Long userId, String deviceIdentifier);

    List<UserFcmTokenEntity> findByUserIdAndIsActiveTrueOrderByLastUsedAtDesc(Long userId);

    Optional<UserFcmTokenEntity> findByIdAndUserId(Long id, Long userId);

    @Query("""
            SELECT DISTINCT t.token
            FROM UserFcmTokenEntity t
            JOIN HomeMemberEntity hm ON hm.user.id = t.user.id
            WHERE hm.home.id = :homeId
              AND t.isActive = TRUE
              AND t.user.isActive = TRUE
            """)
    List<String> findActiveTokensByHomeId(@Param("homeId") Long homeId);

    @Modifying
    @Query("UPDATE UserFcmTokenEntity t SET t.isActive = FALSE, t.updatedAt = :now WHERE t.token IN :tokens AND t.isActive = TRUE")
    int deactivateByTokens(@Param("tokens") Collection<String> tokens, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE UserFcmTokenEntity t SET t.isActive = FALSE, t.updatedAt = :now WHERE t.user.id = :userId AND t.isActive = TRUE")
    int deactivateAllByUserId(@Param("userId") Long userId, @Param("now") Instant now);

    @Modifying
    @Query("DELETE FROM UserFcmTokenEntity t WHERE t.isActive = FALSE AND t.updatedAt < :cutoff")
    int deleteInactiveOlderThan(@Param("cutoff") Instant cutoff);
}
