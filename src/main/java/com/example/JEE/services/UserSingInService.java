package com.example.JEE.services;

import com.example.JEE.dao.AppUserDao;
import com.example.JEE.dao.RefreshTokenDao;
import com.example.JEE.dao.TenantDao;
import com.example.JEE.dao.UserRoleDao;
import com.example.JEE.dto.UserSignInRequest;
import com.example.JEE.dto.UserSignInResponse;
import com.example.JEE.entity.AppUser;
import com.example.JEE.entity.RefreshToken;
import com.example.JEE.entity.Tenant;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import com.example.JEE.services.exception.InvalidCredentialsException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserSingInService {
    private final AppUserDao userDao;
    private final TenantDao tenantDao;
    private final UserRoleDao userRoleDao;
    private final RefreshTokenDao refreshTokenDao;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final IdentityAuditService identityAuditService;

    public UserSingInService(
            AppUserDao userDao,
            TenantDao tenantDao,
            UserRoleDao userRoleDao,
            RefreshTokenDao refreshTokenDao,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            IdentityAuditService identityAuditService) {
        this.userDao = userDao;
        this.tenantDao = tenantDao;
        this.userRoleDao = userRoleDao;
        this.refreshTokenDao = refreshTokenDao;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.identityAuditService = identityAuditService;
    }

    @Transactional
    public AuthenticatedSession signIn(UserSignInRequest request) {
        validate(request);

        Tenant tenant = tenantDao.findBySlug(
                        request.tenantSlug().trim().toLowerCase(Locale.ROOT))
                .orElse(null);
        if (tenant == null || !"ACTIVE".equals(tenant.getStatus())) {
            if (tenant != null) {
                identityAuditService.signInFailed(tenant.getId());
            }
            throw invalidCredentials();
        }

        AppUser user = userDao.findByTenant_IdAndEmailIgnoreCase(
                        tenant.getId(), request.email().trim())
                .filter(candidate -> "ACTIVE".equals(candidate.getStatus()))
                .filter(candidate -> passwordEncoder.matches(
                        request.password(), candidate.getPasswordHash()))
                .orElse(null);
        if (user == null) {
            identityAuditService.signInFailed(tenant.getId());
            throw invalidCredentials();
        }

        AuthenticatedSession session = createSession(user, tenant);
        identityAuditService.userSignedIn(tenant.getId(), user.getId());
        return session;
    }

    @Transactional
    public AuthenticatedSession refresh(String token) {
        if (token == null || token.isBlank()) {
            throw invalidRefreshToken();
        }
        JwtTokenService.RefreshClaims claims = jwtTokenService.validateRefreshToken(token);
        Instant now = Instant.now();
        RefreshToken storedToken = refreshTokenDao.findByTokenHashForUpdate(
                        jwtTokenService.hashToken(token))
                .orElseThrow(this::invalidRefreshToken);
        UUID storedTenantId = storedToken.getUser().getTenant().getId();
        UUID storedUserId = storedToken.getUser().getId();
        if (storedToken.getRevokedAt() != null || !storedToken.getExpiresAt().isAfter(now)) {
            identityAuditService.refreshTokenRejected(storedTenantId, storedUserId);
            throw invalidRefreshToken();
        }

        if (!storedUserId.equals(claims.userId())) {
            identityAuditService.refreshTokenRejected(storedTenantId, storedUserId);
            throw invalidRefreshToken();
        }
        AppUser user = userDao.findByTenant_IdAndId(claims.tenantId(), claims.userId())
                .filter(candidate -> "ACTIVE".equals(candidate.getStatus()))
                .filter(candidate -> "ACTIVE".equals(candidate.getTenant().getStatus()))
                .orElse(null);
        if (user == null) {
            identityAuditService.refreshTokenRejected(storedTenantId, storedUserId);
            throw invalidRefreshToken();
        }

        storedToken.setRevokedAt(now);
        refreshTokenDao.save(storedToken);
        AuthenticatedSession session = createSession(user, user.getTenant());
        identityAuditService.refreshTokenRotated(user.getTenant().getId(), user.getId());
        return session;
    }

    @Transactional
    public void logout(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        refreshTokenDao.findByTokenHashForUpdate(jwtTokenService.hashToken(token))
                .filter(refreshToken -> refreshToken.getRevokedAt() == null)
                .ifPresent(refreshToken -> {
                    refreshToken.setRevokedAt(Instant.now());
                    refreshTokenDao.save(refreshToken);
                    identityAuditService.userLoggedOut(
                            refreshToken.getUser().getTenant().getId(),
                            refreshToken.getUser().getId());
                });
    }

    private AuthenticatedSession createSession(AppUser user, Tenant tenant) {
        List<String> roles = userRoleDao.findAllByUser_Id(user.getId()).stream()
                .map(userRole -> userRole.getRole().getName())
                .sorted()
                .toList();
        if (roles.isEmpty()) {
            throw invalidCredentials();
        }

        JwtTokenService.IssuedToken accessToken =
                jwtTokenService.createAccessToken(user.getId(), tenant.getId(), roles);
        JwtTokenService.IssuedToken refreshToken =
                jwtTokenService.createRefreshToken(user.getId(), tenant.getId(), roles);

        RefreshToken storedToken = new RefreshToken();
        storedToken.setUser(user);
        storedToken.setTokenHash(jwtTokenService.hashToken(refreshToken.value()));
        storedToken.setExpiresAt(refreshToken.expiresAt());
        refreshTokenDao.save(storedToken);

        return new AuthenticatedSession(
                new UserSignInResponse(user.getId(), roles.get(0)),
                accessToken.value(),
                refreshToken.value(),
                accessToken.ttl(),
                refreshToken.ttl());
    }

    private InvalidCredentialsException invalidRefreshToken() {
        return new InvalidCredentialsException("Invalid or expired refresh token");
    }

    private void validate(UserSignInRequest request) {
        if (request == null
                || isBlank(request.tenantSlug())
                || isBlank(request.email())
                || isBlank(request.password())) {
            throw new BusinessRuleViolationException(
                    "Tenant slug, email, and password are required");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private InvalidCredentialsException invalidCredentials() {
        return new InvalidCredentialsException("Invalid tenant or credentials");
    }
}
