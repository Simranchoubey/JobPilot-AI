package com.jobpilot.auth.service;

import com.jobpilot.auth.domain.AccountStatus;
import com.jobpilot.auth.domain.RefreshTokenEntity;
import com.jobpilot.auth.domain.UserEntity;
import com.jobpilot.auth.domain.UserRole;
import com.jobpilot.auth.dto.LoginRequest;
import com.jobpilot.auth.dto.RegisterRequest;
import com.jobpilot.auth.dto.UserResponse;
import com.jobpilot.auth.repository.RefreshTokenRepository;
import com.jobpilot.auth.repository.UserRepository;
import com.jobpilot.candidate.domain.CandidateProfileEntity;
import com.jobpilot.candidate.repository.CandidateProfileRepository;
import com.jobpilot.auth.security.JwtTokenService;
import com.jobpilot.auth.security.TokenHashUtil;
import com.jobpilot.common.error.AuthenticationFailedException;
import com.jobpilot.common.error.ConflictException;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final CandidateProfileRepository profileRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final Clock clock;

    @Autowired
    public AuthService(
            UserRepository userRepository,
            CandidateProfileRepository profileRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService) {
        this(userRepository, profileRepository, refreshTokenRepository, passwordEncoder, jwtTokenService,
                Clock.systemUTC());
    }

    public AuthService(
            UserRepository userRepository,
            CandidateProfileRepository profileRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            Clock clock) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.clock = clock;
    }

    @Transactional
    public AuthSessionResult register(RegisterRequest request, String userAgent, String ipAddress) {
        String normalizedEmail = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists.");
        }

        String fullName = request.fullName().trim();
        String passwordHash = passwordEncoder.encode(request.password());

        // Public registration always creates a CANDIDATE account.
        UserEntity user = userRepository.saveAndFlush(new UserEntity(normalizedEmail, passwordHash, UserRole.CANDIDATE));
        CandidateProfileEntity profile = profileRepository.save(new CandidateProfileEntity(user, fullName));

        IssuedSession session = createSession(user, UUID.randomUUID(), userAgent, ipAddress);
        log.info("Registered candidate userId={}", user.getId());
        return new AuthSessionResult(toUserResponse(user, profile.getFullName()), session.accessToken(), session.refreshToken());
    }

    @Transactional
    public AuthSessionResult login(LoginRequest request, String userAgent, String ipAddress) {
        String normalizedEmail = normalizeEmail(request.email());
        UserEntity user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new AuthenticationFailedException("Invalid email or password."));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new AuthenticationFailedException("Invalid email or password.");
        }

        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new AuthenticationFailedException("This account is not active.");
        }

        user.setLastLoginAt(clock.instant());
        userRepository.save(user);

        String fullName = resolveDisplayName(user);
        IssuedSession session = createSession(user, UUID.randomUUID(), userAgent, ipAddress);
        log.info("User logged in userId={} role={}", user.getId(), user.getRole());
        return new AuthSessionResult(toUserResponse(user, fullName), session.accessToken(), session.refreshToken());
    }

    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public AuthSessionResult refresh(String rawRefreshToken, String userAgent, String ipAddress) {
        JwtTokenService.ParsedRefreshToken parsed = jwtTokenService.parseRefreshToken(rawRefreshToken)
                .orElseThrow(() -> new AuthenticationFailedException("Invalid or expired session."));

        String tokenHash = TokenHashUtil.sha256Hex(rawRefreshToken);
        RefreshTokenEntity stored = refreshTokenRepository.findByTokenHashWithUser(tokenHash)
                .orElseThrow(() -> new AuthenticationFailedException("Invalid or expired session."));

        Instant now = clock.instant();
        if (stored.isRevoked()) {
            // Token reuse detected: invalidate the entire rotation family and commit.
            int revoked = refreshTokenRepository.revokeFamily(stored.getFamilyId(), now);
            log.warn("Refresh token reuse detected userId={} familyId={} revokedCount={}",
                    stored.getUser().getId(), stored.getFamilyId(), revoked);
            throw new AuthenticationFailedException("Session has been revoked. Please sign in again.");
        }

        if (stored.isExpired(now) || !stored.getUser().getId().equals(parsed.userId())) {
            stored.setRevokedAt(now);
            refreshTokenRepository.save(stored);
            throw new AuthenticationFailedException("Session has expired. Please sign in again.");
        }

        UserEntity user = stored.getUser();
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            refreshTokenRepository.revokeFamily(stored.getFamilyId(), now);
            throw new AuthenticationFailedException("This account is not active.");
        }

        IssuedSession nextSession = createSession(user, stored.getFamilyId(), userAgent, ipAddress);
        stored.setRevokedAt(now);
        stored.setReplacedById(nextSession.refreshTokenId());
        refreshTokenRepository.save(stored);

        String fullName = resolveDisplayName(user);
        return new AuthSessionResult(
                toUserResponse(user, fullName), nextSession.accessToken(), nextSession.refreshToken());
    }

    @Transactional
    public void logout(Optional<String> rawRefreshToken) {
        Instant now = clock.instant();
        rawRefreshToken.ifPresent(token -> {
            String tokenHash = TokenHashUtil.sha256Hex(token);
            refreshTokenRepository.findByTokenHashWithUser(tokenHash).ifPresent(stored -> {
                refreshTokenRepository.revokeFamily(stored.getFamilyId(), now);
                log.info("User logged out userId={} familyId={}", stored.getUser().getId(), stored.getFamilyId());
            });
        });
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new AuthenticationFailedException("Account no longer exists."));
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new AuthenticationFailedException("This account is not active.");
        }
        return toUserResponse(user, resolveDisplayName(user));
    }

    private IssuedSession createSession(UserEntity user, UUID familyId, String userAgent, String ipAddress) {
        var accessToken = jwtTokenService.issueAccessToken(user.getId(), user.getEmail(), user.getRole());
        var refreshToken = jwtTokenService.issueRefreshToken(user.getId(), familyId);

        String tokenHash = TokenHashUtil.sha256Hex(refreshToken.value());
        String truncatedAgent = truncate(userAgent, 512);
        String truncatedIp = truncate(ipAddress, 64);

        RefreshTokenEntity entity = refreshTokenRepository.save(new RefreshTokenEntity(
                user, tokenHash, familyId, refreshToken.expiresAt(), truncatedAgent, truncatedIp));
        return new IssuedSession(accessToken.value(), refreshToken.value(), entity.getId());
    }

    private String resolveDisplayName(UserEntity user) {
        return profileRepository.findByUserId(user.getId())
                .map(CandidateProfileEntity::getFullName)
                .orElse(user.getEmail());
    }

    private UserResponse toUserResponse(UserEntity user, String fullName) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                fullName,
                user.getRole(),
                user.getAccountStatus(),
                user.getCreatedAt()
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private record IssuedSession(String accessToken, String refreshToken, UUID refreshTokenId) {
    }

    public record AuthSessionResult(UserResponse user, String accessToken, String refreshToken) {
    }
}
