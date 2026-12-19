package vn.edu.hust.smarthome;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.HomeEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.DeviceRepository;
import vn.edu.hust.smarthome.security.CustomUserDetailsService;
import vn.edu.hust.smarthome.security.HomePermissionService;
import vn.edu.hust.smarthome.security.JwtTokenProvider;
import vn.edu.hust.smarthome.security.StompAuthChannelInterceptor;
import vn.edu.hust.smarthome.security.UserPrincipal;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private CustomUserDetailsService userDetailsService;
    @Mock
    private HomePermissionService homePermissionService;
    @Mock
    private DeviceRepository deviceRepository;
    @Mock
    private MessageChannel channel;

    private StompAuthChannelInterceptor interceptor;
    private UserPrincipal userPrincipal;
    private UserPrincipal adminPrincipal;

    @BeforeEach
    void setUp() {
        interceptor = new StompAuthChannelInterceptor(
                jwtTokenProvider,
                userDetailsService,
                homePermissionService,
                deviceRepository
        );
        userPrincipal = new UserPrincipal(UserEntity.builder()
                .id(10L)
                .username("alice")
                .email("alice@test.local")
                .passwordHash("hash")
                .fullName("Alice")
                .systemRole(SystemRole.ROLE_USER)
                .isActive(true)
                .build());
        adminPrincipal = new UserPrincipal(UserEntity.builder()
                .id(1L)
                .username("admin")
                .email("admin@test.local")
                .passwordHash("hash")
                .fullName("Admin")
                .systemRole(SystemRole.ROLE_ADMIN)
                .isActive(true)
                .build());
    }

    @Test
    void connect_WithValidBearerToken_SetsUserPrincipal() {
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("alice");
        when(jwtTokenProvider.parseAndValidateAccessToken("valid-jwt")).thenReturn(claims);
        when(userDetailsService.loadUserByUsername("alice")).thenReturn(userPrincipal);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader(HttpHeaders.AUTHORIZATION, "Bearer valid-jwt");
        accessor.setLeaveMutable(true);
        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        interceptor.preSend(msg, channel);

        assertNotNull(accessor.getUser());
        assertEquals("alice", accessor.getUser().getName());
    }

    @Test
    void connect_MissingOrInvalidToken_ThrowsAccessDenied() {
        StompHeaderAccessor missing = StompHeaderAccessor.create(StompCommand.CONNECT);
        missing.setLeaveMutable(true);
        Message<byte[]> missingMsg = MessageBuilder.createMessage(new byte[0], missing.getMessageHeaders());
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(missingMsg, channel));

        when(jwtTokenProvider.parseAndValidateAccessToken("bad-jwt")).thenThrow(new JwtException("expired"));
        StompHeaderAccessor invalid = StompHeaderAccessor.create(StompCommand.CONNECT);
        invalid.setNativeHeader(HttpHeaders.AUTHORIZATION, "Bearer bad-jwt");
        invalid.setLeaveMutable(true);
        Message<byte[]> invalidMsg = MessageBuilder.createMessage(new byte[0], invalid.getMessageHeaders());
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(invalidMsg, channel));
    }

    @Test
    void subscribe_HomeTopics_RespectsHomeMembership() {
        when(homePermissionService.canAccessHome(userPrincipal, 1L)).thenReturn(true);
        when(homePermissionService.canAccessHome(userPrincipal, 2L)).thenReturn(false);

        interceptor.preSend(subscribeMsg(userPrincipal, "/topic/homes/1/telemetry"), channel);
        interceptor.preSend(subscribeMsg(userPrincipal, "/topic/homes/1/lifecycle"), channel);
        interceptor.preSend(subscribeMsg(userPrincipal, "/topic/homes/1/alerts"), channel);

        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(subscribeMsg(userPrincipal, "/topic/homes/2/telemetry"), channel));
        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(subscribeMsg(userPrincipal, "/topic/homes/1/unknown"), channel));
        interceptor.preSend(subscribeMsg(adminPrincipal, "/topic/homes/99/alerts"), channel);
    }

    @Test
    void subscribe_DeviceTelemetry_ChecksHomeOwnershipAndPermission() {
        DeviceEntity device = DeviceEntity.builder()
                .id("dev-1")
                .home(HomeEntity.builder().id(1L).build())
                .build();
        when(deviceRepository.findById("dev-1")).thenReturn(Optional.of(device));
        when(homePermissionService.canAccessDevice(userPrincipal, "dev-1")).thenReturn(true);

        interceptor.preSend(subscribeMsg(userPrincipal, "/topic/homes/1/devices/dev-1/telemetry"), channel);

        assertThrows(AccessDeniedException.class,
                () -> interceptor.preSend(subscribeMsg(userPrincipal, "/topic/homes/2/devices/dev-1/telemetry"), channel));
    }

    private Message<byte[]> subscribeMsg(UserPrincipal principal, String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination(destination);
        accessor.setUser(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
