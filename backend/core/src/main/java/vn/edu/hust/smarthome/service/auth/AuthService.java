package vn.edu.hust.smarthome.service.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hust.smarthome.common.api.exception.BadRequestException;
import vn.edu.hust.smarthome.common.api.exception.DuplicateResourceException;
import vn.edu.hust.smarthome.common.api.exception.ResourceNotFoundException;
import vn.edu.hust.smarthome.dto.auth.AuthTokenResponse;
import vn.edu.hust.smarthome.dto.auth.ChangePasswordRequest;
import vn.edu.hust.smarthome.dto.auth.HomeMembershipDto;
import vn.edu.hust.smarthome.dto.auth.LoginRequest;
import vn.edu.hust.smarthome.dto.auth.LogoutRequest;
import vn.edu.hust.smarthome.dto.auth.RefreshTokenRequest;
import vn.edu.hust.smarthome.dto.auth.RegisterRequest;
import vn.edu.hust.smarthome.dto.auth.UserProfileResponse;
import vn.edu.hust.smarthome.entity.RefreshTokenEntity;
import vn.edu.hust.smarthome.entity.UserEntity;
import vn.edu.hust.smarthome.entity.enums.SystemRole;
import vn.edu.hust.smarthome.exception.UnauthorizedException;
import vn.edu.hust.smarthome.repository.HomeMemberRepository;
import vn.edu.hust.smarthome.repository.RefreshTokenRepository;
import vn.edu.hust.smarthome.repository.UserRepository;
import vn.edu.hust.smarthome.security.JwtTokenProvider;
import vn.edu.hust.smarthome.security.UserPrincipal;
import vn.edu.hust.smarthome.service.fcm.FcmTokenService;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final HomeMemberRepository homeMemberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final FcmTokenService fcmTokenService;

    @Transactional
    public AuthTokenResponse register(RegisterRequest request) {
        String normalizedUsername = request.getUsername().trim();
        String normalizedEmail = request.getEmail().trim().toLowerCase();

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new DuplicateResourceException("auth.error.username_exists", normalizedUsername);
        }
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("auth.error.email_exists", normalizedEmail);
        }

        UserEntity user = userRepository.saveAndFlush(UserEntity.builder()
                .username(normalizedUsername)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .systemRole(SystemRole.ROLE_USER)
                .isActive(Boolean.TRUE)
                .build());

        return issueTokenPair(user);
    }

    @Transactional
    public AuthTokenResponse login(LoginRequest request) {
        String identifier = request.getUsernameOrEmail().trim();
        UserEntity user = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(identifier.toLowerCase()))
                .orElseThrow(() -> new UnauthorizedException("auth.error.invalid_credentials"));

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new UnauthorizedException("auth.error.account_disabled");
        }
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new UnauthorizedException("auth.error.invalid_credentials");
        }

        return issueTokenPair(user);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthTokenResponse refresh(RefreshTokenRequest request) {
        String tokenHash = jwtTokenProvider.sha256Hex(request.getRefreshToken().trim());
        RefreshTokenEntity existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("auth.error.invalid_refresh_token"));

        UserEntity user = existing.getUser();

        // Reuse detection: if an already-revoked token is replayed, invalidate all sessions for safety
        if (Boolean.TRUE.equals(existing.getRevoked())) {
            refreshTokenRepository.revokeAllByUserId(user.getId());
            throw new UnauthorizedException("auth.error.refresh_token_revoked");
        }

        if (existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(Boolean.TRUE);
            refreshTokenRepository.save(existing);
            throw new UnauthorizedException("auth.error.refresh_token_expired");
        }

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new UnauthorizedException("auth.error.account_disabled");
        }

        existing.setRevoked(Boolean.TRUE);
        refreshTokenRepository.save(existing);

        return issueTokenPair(user);
    }

    @Transactional
    public void logout(UserPrincipal currentUser, LogoutRequest request) {
        if (request == null || Boolean.TRUE.equals(request.getLogoutAll())
                || request.getRefreshToken() == null || request.getRefreshToken().isBlank()) {
            refreshTokenRepository.revokeAllByUserId(currentUser.getId());
            fcmTokenService.deactivateAllTokensForUser(currentUser.getId());
            return;
        }

        String tokenHash = jwtTokenProvider.sha256Hex(request.getRefreshToken().trim());
        refreshTokenRepository.findByTokenHash(tokenHash)
                .filter(token -> token.getUser().getId().equals(currentUser.getId()))
                .ifPresent(token -> {
                    token.setRevoked(Boolean.TRUE);
                    refreshTokenRepository.save(token);
                });

        if (request.getFcmToken() != null && !request.getFcmToken().isBlank()) {
            fcmTokenService.unregisterToken(currentUser, request.getFcmToken());
        }
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentUserProfile(UserPrincipal currentUser) {
        UserEntity user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", currentUser.getId()));
        return buildUserProfile(user);
    }

    @Transactional
    public void changePassword(UserPrincipal currentUser, ChangePasswordRequest request) {
        UserEntity user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", currentUser.getId()));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("auth.error.invalid_current_password");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllByUserId(user.getId());
    }

    private AuthTokenResponse issueTokenPair(UserEntity user) {
        UserPrincipal principal = new UserPrincipal(user);
        String accessToken = jwtTokenProvider.generateAccessToken(principal);
        String rawRefreshToken = jwtTokenProvider.generateRefreshTokenValue();

        refreshTokenRepository.save(RefreshTokenEntity.builder()
                .user(user)
                .tokenHash(jwtTokenProvider.sha256Hex(rawRefreshToken))
                .expiresAt(jwtTokenProvider.calculateRefreshTokenExpiry())
                .revoked(Boolean.FALSE)
                .build());

        return AuthTokenResponse.builder()
                .tokenType("Bearer")
                .accessToken(accessToken)
                .refreshToken(rawRefreshToken)
                .expiresInSeconds(jwtTokenProvider.getAccessExpirationSeconds())
                .user(buildUserProfile(user))
                .build();
    }

    private UserProfileResponse buildUserProfile(UserEntity user) {
        List<HomeMembershipDto> homes = homeMemberRepository.findByUserId(user.getId()).stream()
                .map(member -> HomeMembershipDto.builder()
                        .homeId(member.getHome().getId())
                        .homeName(member.getHome().getName())
                        .homeRole(member.getHomeRole())
                        .build())
                .toList();

        return UserProfileResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .systemRole(user.getSystemRole())
                .isActive(user.getIsActive())
                .createdAt(user.getCreatedAt())
                .homes(homes)
                .build();
    }
}
