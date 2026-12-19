package com.jobpilot.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jobpilot.auth.config.AuthProperties;
import com.jobpilot.auth.domain.UserRole;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtTokenServiceTest {

    private static final String SECRET = "unit-test-jwt-secret-key-at-least-32-bytes-long";

    private AuthProperties properties(String secret, Duration accessTtl, Duration refreshTtl) {
        return new AuthProperties(secret, "jobpilot-ai", accessTtl, refreshTtl, false, "Lax",
                "jp_access", "jp_refresh", 4);
    }

    @Test
    void rejectsSecretShorterThan32Bytes() {
        assertThatThrownBy(() -> new JwtTokenService(properties("too-short", Duration.ofMinutes(15), Duration.ofDays(7))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void parsesValidAccessTokenAndRejectsTokenTypeConfusion() {
        Instant now = Instant.parse("2026-12-18T12:00:00Z");
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        JwtTokenService service = new JwtTokenService(
                properties(SECRET, Duration.ofMinutes(15), Duration.ofDays(7)), clock);

        UUID userId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();
        var access = service.issueAccessToken(userId, "user@example.com", UserRole.CANDIDATE);
        var refresh = service.issueRefreshToken(userId, familyId);

        assertThat(service.parseAccessToken(access.value())).hasValueSatisfying(principal -> {
            assertThat(principal.userId()).isEqualTo(userId);
            assertThat(principal.email()).isEqualTo("user@example.com");
            assertThat(principal.role()).isEqualTo(UserRole.CANDIDATE);
        });
        assertThat(service.parseAccessToken(refresh.value())).isEmpty();
        assertThat(service.parseRefreshToken(access.value())).isEmpty();
        assertThat(service.parseRefreshToken(refresh.value())).isPresent();
    }

    @Test
    void rejectsExpiredAccessAndRefreshTokens() {
        Instant issuedAt = Instant.parse("2026-12-18T12:00:00Z");
        JwtTokenService issuer = new JwtTokenService(
                properties(SECRET, Duration.ofMinutes(15), Duration.ofHours(1)),
                Clock.fixed(issuedAt, ZoneOffset.UTC));
        JwtTokenService verifierAfterExpiry = new JwtTokenService(
                properties(SECRET, Duration.ofMinutes(15), Duration.ofHours(1)),
                Clock.fixed(issuedAt.plus(Duration.ofHours(2)), ZoneOffset.UTC));

        UUID userId = UUID.randomUUID();
        var access = issuer.issueAccessToken(userId, "user@example.com", UserRole.CANDIDATE);
        var refresh = issuer.issueRefreshToken(userId, UUID.randomUUID());

        assertThat(verifierAfterExpiry.parseAccessToken(access.value())).isEmpty();
        assertThat(verifierAfterExpiry.parseRefreshToken(refresh.value())).isEmpty();
    }

    @Test
    void rejectsTamperedToken() {
        JwtTokenService service = new JwtTokenService(
                properties(SECRET, Duration.ofMinutes(15), Duration.ofDays(7)));
        var access = service.issueAccessToken(UUID.randomUUID(), "user@example.com", UserRole.CANDIDATE);
        String tampered = access.value().substring(0, access.value().length() - 3) + "abc";

        assertThat(service.parseAccessToken(tampered)).isEmpty();
    }
}
