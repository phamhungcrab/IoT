package vn.edu.hust.smarthome.service.fcm;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.config.SmarthomeProperties;
import vn.edu.hust.smarthome.dto.fcm.FcmTokenResponse;
import vn.edu.hust.smarthome.dto.fcm.RegisterFcmTokenRequest;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.UserFcmTokenEntity;
import vn.edu.hust.smarthome.entity.enums.FcmPlatform;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.UserFcmTokenRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.UserPrincipal;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FcmTokenServiceTest {

    @Mock
    private UserFcmTokenRepository userFcmTokenRepository;
    @Mock
    private UserRepository userRepository;

    private SmarthomeProperties properties;
    private FcmTokenService fcmTokenService;

    private UserEntity userA;
    private UserEntity userB;
    private UserPrincipal principalA;
    private UserPrincipal principalB;

    @BeforeEach
    void setUp() {
        properties = new SmarthomeProperties();
        fcmTokenService = new FcmTokenService(userFcmTokenRepository, userRepository, properties);

        userA = UserEntity.builder()
                .id(1L)
                .username("usera")
                .email("a@example.com")
                .passwordHash("hash")
                .fullName("User A")
                .systemRole(SystemRole.ROLE_USER)
                .isActive(Boolean.TRUE)
                .build();
        userB = UserEntity.builder()
                .id(2L)
                .username("userb")
                .email("b@example.com")
                .passwordHash("hash")
                .fullName("User B")
                .systemRole(SystemRole.ROLE_USER)
                .isActive(Boolean.TRUE)
                .build();
        principalA = new UserPrincipal(userA);
        principalB = new UserPrincipal(userB);
    }

    @Test
    void registerOrUpdateToken_createsNewActiveTokenAndMasksPreview() {
        when(userRepository.getReferenceById(1L)).thenReturn(userA);
        when(userFcmTokenRepository.findByUserIdAndDeviceIdentifierAndIsActiveTrue(1L, "android-dev-1"))
                .thenReturn(List.of());
        when(userFcmTokenRepository.findByToken("token-abcdef123456")).thenReturn(Optional.empty());
        when(userFcmTokenRepository.save(any(UserFcmTokenEntity.class))).thenAnswer(inv -> {
            UserFcmTokenEntity entity = inv.getArgument(0);
            entity.setId(10L);
            return entity;
        });

        RegisterFcmTokenRequest req = RegisterFcmTokenRequest.builder()
                .token("  token-abcdef123456  ")
                .platform(FcmPlatform.ANDROID)
                .deviceIdentifier(" android-dev-1 ")
                .deviceName(" Pixel 9 ")
                .build();

        FcmTokenResponse response = fcmTokenService.registerOrUpdateToken(principalA, req);

        assertEquals(10L, response.getId());
        assertEquals(FcmPlatform.ANDROID, response.getPlatform());
        assertEquals("android-dev-1", response.getDeviceIdentifier());
        assertEquals("Pixel 9", response.getDeviceName());
        assertEquals("token-***", response.getTokenPreview());
        assertTrue(response.getIsActive());

        ArgumentCaptor<UserFcmTokenEntity> captor = ArgumentCaptor.forClass(UserFcmTokenEntity.class);
        verify(userFcmTokenRepository).save(captor.capture());
        assertEquals("token-abcdef123456", captor.getValue().getToken());
        assertEquals(1L, captor.getValue().getUser().getId());
    }

    @Test
    void registerOrUpdateToken_reassignsExistingTokenToNewUser() {
        UserFcmTokenEntity existing = UserFcmTokenEntity.builder()
                .id(5L)
                .user(userA)
                .token("shared-device-token")
                .platform(FcmPlatform.ANDROID)
                .isActive(Boolean.TRUE)
                .lastUsedAt(Instant.now().minusSeconds(3600))
                .createdAt(Instant.now().minusSeconds(7200))
                .updatedAt(Instant.now().minusSeconds(3600))
                .build();

        when(userRepository.getReferenceById(2L)).thenReturn(userB);
        when(userFcmTokenRepository.findByToken("shared-device-token")).thenReturn(Optional.of(existing));
        when(userFcmTokenRepository.save(any(UserFcmTokenEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        RegisterFcmTokenRequest req = RegisterFcmTokenRequest.builder()
                .token("shared-device-token")
                .platform(FcmPlatform.IOS)
                .deviceName("iPhone")
                .build();

        FcmTokenResponse response = fcmTokenService.registerOrUpdateToken(principalB, req);

        assertEquals(5L, response.getId());
        assertEquals(2L, existing.getUser().getId());
        assertEquals(FcmPlatform.IOS, existing.getPlatform());
        assertTrue(existing.getIsActive());
    }

    @Test
    void registerOrUpdateToken_deactivatesPreviousActiveTokenForSameDeviceIdentifier() {
        UserFcmTokenEntity oldToken = UserFcmTokenEntity.builder()
                .id(1L)
                .user(userA)
                .token("old-token")
                .platform(FcmPlatform.ANDROID)
                .deviceIdentifier("phone-01")
                .isActive(Boolean.TRUE)
                .build();

        when(userRepository.getReferenceById(1L)).thenReturn(userA);
        when(userFcmTokenRepository.findByUserIdAndDeviceIdentifierAndIsActiveTrue(1L, "phone-01"))
                .thenReturn(List.of(oldToken));
        when(userFcmTokenRepository.findByToken("new-token")).thenReturn(Optional.empty());
        when(userFcmTokenRepository.save(any(UserFcmTokenEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        fcmTokenService.registerOrUpdateToken(principalA, RegisterFcmTokenRequest.builder()
                .token("new-token")
                .platform(FcmPlatform.ANDROID)
                .deviceIdentifier("phone-01")
                .build());

        assertFalse(oldToken.getIsActive());
        verify(userFcmTokenRepository).save(oldToken);
    }

    @Test
    void unregisterToken_onlyDeactivatesWhenOwnedByCurrentUser() {
        UserFcmTokenEntity foreignToken = UserFcmTokenEntity.builder()
                .id(7L)
                .user(userB)
                .token("foreign-token")
                .platform(FcmPlatform.ANDROID)
                .isActive(Boolean.TRUE)
                .build();
        when(userFcmTokenRepository.findByToken("foreign-token")).thenReturn(Optional.of(foreignToken));

        fcmTokenService.unregisterToken(principalA, "foreign-token");

        assertTrue(foreignToken.getIsActive());
        verify(userFcmTokenRepository, never()).save(any());
    }

    @Test
    void unregisterTokenById_throwsNotFoundForForeignOrMissingToken() {
        when(userFcmTokenRepository.findByIdAndUserId(99L, 1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> fcmTokenService.unregisterTokenById(principalA, 99L));
    }

    @Test
    void listMyActiveTokens_returnsMappedActiveTokens() {
        UserFcmTokenEntity active = UserFcmTokenEntity.builder()
                .id(3L)
                .user(userA)
                .token("abcdef123456")
                .platform(FcmPlatform.ANDROID)
                .deviceName("Galaxy")
                .isActive(Boolean.TRUE)
                .lastUsedAt(Instant.now())
                .createdAt(Instant.now())
                .build();
        when(userFcmTokenRepository.findByUserIdAndIsActiveTrueOrderByLastUsedAtDesc(1L))
                .thenReturn(List.of(active));

        List<FcmTokenResponse> list = fcmTokenService.listMyActiveTokens(principalA);

        assertEquals(1, list.size());
        assertEquals("abcdef***", list.get(0).getTokenPreview());
    }

    @Test
    void deactivateInvalidTokens_delegatesToRepository() {
        when(userFcmTokenRepository.deactivateByTokens(eq(List.of("dead-1", "dead-2")), any(Instant.class)))
                .thenReturn(2);

        int count = fcmTokenService.deactivateInvalidTokens(List.of("dead-1", "dead-2"));

        assertEquals(2, count);
    }
}
