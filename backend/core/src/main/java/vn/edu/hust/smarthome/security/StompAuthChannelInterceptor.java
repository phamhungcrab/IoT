package vn.edu.hust.smarthome.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.entity.DeviceEntity;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.repository.DeviceRepository;

import java.security.Principal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String USER_ERRORS_DEST = "/user/queue/errors";

    private static final Pattern HOME_TOPIC_PATTERN =
            Pattern.compile("^/topic/homes/(\\d+)/(telemetry|lifecycle|alerts)$");
    private static final Pattern DEVICE_TELEMETRY_TOPIC_PATTERN =
            Pattern.compile("^/topic/homes/(\\d+)/devices/([^/]+)/telemetry$");

    private final JwtTokenProvider jwtTokenProvider;
    private final CustomUserDetailsService userDetailsService;
    private final HomePermissionService homePermissionService;
    private final DeviceRepository deviceRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (command == StompCommand.CONNECT) {
            authenticateConnect(accessor);
        } else if (command == StompCommand.SUBSCRIBE) {
            authorizeSubscribe(accessor);
        }
        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || authHeader.isBlank()) {
            authHeader = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION.toLowerCase());
        }
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            throw new AccessDeniedException("Missing Bearer token in STOMP CONNECT header");
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            throw new AccessDeniedException("Empty Bearer token in STOMP CONNECT header");
        }

        try {
            Claims claims = jwtTokenProvider.parseAndValidateAccessToken(token);
            String username = claims.getSubject();
            UserDetails userDetails = userDetailsService.loadUserByUsername(username);
            if (!userDetails.isEnabled() || !(userDetails instanceof UserPrincipal principal)) {
                throw new AccessDeniedException("User account is disabled");
            }
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    principal,
                    null,
                    principal.getAuthorities()
            );
            accessor.setUser(auth);
        } catch (JwtException | UsernameNotFoundException | IllegalArgumentException ex) {
            log.debug("Rejected STOMP CONNECT due to invalid token: {}", ex.getMessage());
            throw new AccessDeniedException("Invalid or expired access token", ex);
        }
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        UserPrincipal principal = extractPrincipal(accessor.getUser());
        if (principal == null) {
            throw new AccessDeniedException("Unauthenticated STOMP SUBSCRIBE request");
        }

        String destination = accessor.getDestination();
        if (destination == null || destination.isBlank()) {
            throw new AccessDeniedException("Missing STOMP subscription destination");
        }

        if (USER_ERRORS_DEST.equals(destination)) {
            return;
        }

        Matcher deviceMatcher = DEVICE_TELEMETRY_TOPIC_PATTERN.matcher(destination);
        if (deviceMatcher.matches()) {
            Long homeId = parseHomeId(deviceMatcher.group(1));
            String deviceId = deviceMatcher.group(2);
            authorizeDeviceSubscription(principal, homeId, deviceId);
            return;
        }

        Matcher homeMatcher = HOME_TOPIC_PATTERN.matcher(destination);
        if (homeMatcher.matches()) {
            Long homeId = parseHomeId(homeMatcher.group(1));
            authorizeHomeSubscription(principal, homeId);
            return;
        }

        throw new AccessDeniedException("Subscription destination is not allowed: " + destination);
    }

    private void authorizeHomeSubscription(UserPrincipal principal, Long homeId) {
        if (principal.getSystemRole() == SystemRole.ROLE_ADMIN) {
            return;
        }
        try {
            if (!homePermissionService.canAccessHome(principal, homeId)) {
                throw new AccessDeniedException("Forbidden home stream subscription: " + homeId);
            }
        } catch (ResourceNotFoundException ex) {
            throw new AccessDeniedException("Home not found: " + homeId, ex);
        }
    }

    private void authorizeDeviceSubscription(UserPrincipal principal, Long homeId, String deviceId) {
        DeviceEntity device = deviceRepository.findById(deviceId)
                .orElseThrow(() -> new AccessDeniedException("Device not found: " + deviceId));
        if (!device.getHome().getId().equals(homeId)) {
            throw new AccessDeniedException("Device " + deviceId + " does not belong to home " + homeId);
        }
        if (principal.getSystemRole() == SystemRole.ROLE_ADMIN) {
            return;
        }
        try {
            if (!homePermissionService.canAccessDevice(principal, deviceId)) {
                throw new AccessDeniedException("Forbidden device stream subscription: " + deviceId);
            }
        } catch (ResourceNotFoundException ex) {
            throw new AccessDeniedException("Device not found: " + deviceId, ex);
        }
    }

    private UserPrincipal extractPrincipal(Principal user) {
        if (user instanceof Authentication authentication && authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        if (user instanceof UserPrincipal principal) {
            return principal;
        }
        return null;
    }

    private Long parseHomeId(String rawHomeId) {
        try {
            return Long.parseLong(rawHomeId);
        } catch (NumberFormatException ex) {
            throw new AccessDeniedException("Invalid homeId in destination: " + rawHomeId, ex);
        }
    }
}
