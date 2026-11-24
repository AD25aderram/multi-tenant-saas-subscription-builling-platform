package com.example.JEE.services;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import com.example.JEE.services.exception.InvalidCredentialsException;

@Service
public class JwtTokenService {
    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;
    private final String issuer;
    private final Duration accessTokenTtl;
    private final Duration refreshTokenTtl;

    public JwtTokenService(
            JwtEncoder jwtEncoder,
            JwtDecoder jwtDecoder,
            @Value("${app.auth.jwt.issuer}") String issuer,
            @Value("${app.auth.jwt.access-ttl:PT15M}") Duration accessTokenTtl,
            @Value("${app.auth.jwt.refresh-ttl:P30D}") Duration refreshTokenTtl) {
        if (accessTokenTtl.isZero() || accessTokenTtl.isNegative()
                || refreshTokenTtl.isZero() || refreshTokenTtl.isNegative()) {
            throw new IllegalArgumentException("JWT token lifetimes must be positive");
        }
        this.jwtEncoder = jwtEncoder;
        this.jwtDecoder = jwtDecoder;
        this.issuer = issuer;
        this.accessTokenTtl = accessTokenTtl;
        this.refreshTokenTtl = refreshTokenTtl;
    }

    public IssuedToken createAccessToken(UUID userId, UUID tenantId, List<String> roles) {
        return createToken(userId, tenantId, roles, "access", accessTokenTtl);
    }

    public IssuedToken createRefreshToken(UUID userId, UUID tenantId, List<String> roles) {
        return createToken(userId, tenantId, roles, "refresh", refreshTokenTtl);
    }

    public RefreshClaims validateRefreshToken(String token) {
        Jwt decoded;
        try {
            decoded = jwtDecoder.decode(token);
        } catch (JwtException | IllegalArgumentException exception) {
            throw invalidRefreshToken();
        }
        if (!"refresh".equals(decoded.getClaimAsString("token_use"))) {
            throw invalidRefreshToken();
        }

        String userId = decoded.getClaimAsString("user_id");
        String tenantId = decoded.getClaimAsString("tenant_id");
        if (userId == null || tenantId == null || decoded.getSubject() == null
                || !decoded.getSubject().equals(userId)) {
            throw invalidRefreshToken();
        }
        try {
            return new RefreshClaims(UUID.fromString(userId), UUID.fromString(tenantId));
        } catch (IllegalArgumentException exception) {
            throw invalidRefreshToken();
        }
    }

    public String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private IssuedToken createToken(
            UUID userId,
            UUID tenantId,
            List<String> roles,
            String tokenUse,
            Duration ttl) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(ttl);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim("user_id", userId.toString())
                .claim("tenant_id", tenantId.toString())
                .claim("role", roles.get(0))
                .claim("roles", roles)
                .claim("token_use", tokenUse)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        String value = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(value, expiresAt, ttl);
    }

    private InvalidCredentialsException invalidRefreshToken() {
        return new InvalidCredentialsException("Invalid or expired refresh token");
    }

    public record IssuedToken(String value, Instant expiresAt, Duration ttl) {}

    public record RefreshClaims(UUID userId, UUID tenantId) {}
}
