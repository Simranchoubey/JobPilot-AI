package com.jobpilot.auth.security;

import com.jobpilot.auth.config.AuthProperties;
import com.jobpilot.auth.domain.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService {

    private static final String CLAIM_TYPE = "typ";
    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_FAMILY = "fam";
    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_REFRESH = "refresh";

    private final AuthProperties properties;
    private final SecretKey signingKey;
    private final Clock clock;

    @Autowired
    public JwtTokenService(AuthProperties properties) {
        this(properties, Clock.systemUTC());
    }

    public JwtTokenService(AuthProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        byte[] keyBytes = properties.jwtSecret() == null
                ? new byte[0]
                : properties.jwtSecret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                    "jobpilot.auth.jwt-secret (JWT_SECRET) must be configured and at least 32 bytes long.");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public IssuedToken issueAccessToken(UUID userId, String email, UserRole role) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.accessTokenTtl());
        UUID tokenId = UUID.randomUUID();
        String jwt = Jwts.builder()
                .issuer(properties.issuer())
                .subject(userId.toString())
                .id(tokenId.toString())
                .claim(CLAIM_TYPE, TYPE_ACCESS)
                .claim(CLAIM_EMAIL, email)
                .claim(CLAIM_ROLE, role.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
        return new IssuedToken(jwt, tokenId, expiresAt);
    }

    public IssuedRefreshToken issueRefreshToken(UUID userId, UUID familyId) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.refreshTokenTtl());
        UUID tokenId = UUID.randomUUID();
        String jwt = Jwts.builder()
                .issuer(properties.issuer())
                .subject(userId.toString())
                .id(tokenId.toString())
                .claim(CLAIM_TYPE, TYPE_REFRESH)
                .claim(CLAIM_FAMILY, familyId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
        return new IssuedRefreshToken(jwt, tokenId, familyId, expiresAt);
    }

    public Optional<AuthUserPrincipal> parseAccessToken(String token) {
        return parseClaims(token)
                .filter(claims -> TYPE_ACCESS.equals(claims.get(CLAIM_TYPE, String.class)))
                .flatMap(claims -> {
                    try {
                        UUID userId = UUID.fromString(claims.getSubject());
                        String email = claims.get(CLAIM_EMAIL, String.class);
                        String roleStr = claims.get(CLAIM_ROLE, String.class);
                        if (email == null || roleStr == null) {
                            return Optional.empty();
                        }
                        UserRole role = UserRole.valueOf(roleStr);
                        return Optional.of(new AuthUserPrincipal(userId, email, role));
                    } catch (IllegalArgumentException ex) {
                        return Optional.empty();
                    }
                });
    }

    public Optional<ParsedRefreshToken> parseRefreshToken(String token) {
        return parseClaims(token)
                .filter(claims -> TYPE_REFRESH.equals(claims.get(CLAIM_TYPE, String.class)))
                .flatMap(claims -> {
                    try {
                        UUID userId = UUID.fromString(claims.getSubject());
                        UUID tokenId = UUID.fromString(claims.getId());
                        UUID familyId = UUID.fromString(claims.get(CLAIM_FAMILY, String.class));
                        Instant expiresAt = claims.getExpiration().toInstant();
                        return Optional.of(new ParsedRefreshToken(userId, tokenId, familyId, expiresAt));
                    } catch (IllegalArgumentException | NullPointerException ex) {
                        return Optional.empty();
                    }
                });
    }

    private Optional<Claims> parseClaims(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(properties.issuer())
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return Optional.of(claims);
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    public record IssuedToken(String value, UUID tokenId, Instant expiresAt) {
    }

    public record IssuedRefreshToken(String value, UUID tokenId, UUID familyId, Instant expiresAt) {
    }

    public record ParsedRefreshToken(UUID userId, UUID tokenId, UUID familyId, Instant expiresAt) {
    }
}
