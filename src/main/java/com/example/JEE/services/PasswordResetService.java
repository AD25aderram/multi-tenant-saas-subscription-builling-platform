package com.example.JEE.services;

import com.example.JEE.dao.AppUserDao;
import com.example.JEE.dao.PasswordResetTokenDao;
import com.example.JEE.dao.RefreshTokenDao;
import com.example.JEE.dao.TenantDao;
import com.example.JEE.dto.PasswordResetCompletionRequest;
import com.example.JEE.dto.PasswordResetRequest;
import com.example.JEE.entity.AppUser;
import com.example.JEE.entity.PasswordResetToken;
import com.example.JEE.entity.Tenant;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import com.example.JEE.services.exception.EmailDeliveryUnavailableException;
import com.example.JEE.services.exception.InvalidCredentialsException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Duration REQUEST_COOLDOWN = Duration.ofMinutes(1);

    private final AppUserDao appUserDao;
    private final PasswordResetTokenDao passwordResetTokenDao;
    private final RefreshTokenDao refreshTokenDao;
    private final TenantDao tenantDao;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final IdentityAuditService identityAuditService;
    private final ObjectProvider<EmailSender> emailSenderProvider;
    private final TransactionTemplate transactionTemplate;
    private final Duration tokenTtl;
    private final String publicBaseUrl;

    public PasswordResetService(
            AppUserDao appUserDao,
            PasswordResetTokenDao passwordResetTokenDao,
            RefreshTokenDao refreshTokenDao,
            TenantDao tenantDao,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            IdentityAuditService identityAuditService,
            ObjectProvider<EmailSender> emailSenderProvider,
            PlatformTransactionManager transactionManager,
            @Value("${app.auth.password-reset-ttl:PT30M}") Duration tokenTtl,
            @Value("${app.auth.public-base-url:http://localhost:8080}") String publicBaseUrl) {
        if (tokenTtl.compareTo(Duration.ofMinutes(1)) < 0) {
            throw new IllegalArgumentException("Password reset token lifetime must be at least one minute");
        }
        this.appUserDao = appUserDao;
        this.passwordResetTokenDao = passwordResetTokenDao;
        this.refreshTokenDao = refreshTokenDao;
        this.tenantDao = tenantDao;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.identityAuditService = identityAuditService;
        this.emailSenderProvider = emailSenderProvider;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.tokenTtl = tokenTtl;
        this.publicBaseUrl = validatePublicBaseUrl(publicBaseUrl);
    }

    public void requestPasswordReset(PasswordResetRequest request) {
        validateRequest(request);
        EmailSender emailSender = emailSenderProvider.getIfAvailable();
        if (emailSender == null) {
            throw new EmailDeliveryUnavailableException(
                    "Password reset email is not configured");
        }

        ResetEmail resetEmail = transactionTemplate.execute(status -> prepareResetEmail(request));
        if (resetEmail == null) {
            return;
        }

        try {
            emailSender.sendPasswordReset(
                    resetEmail.email(), createResetUrl(resetEmail.rawToken()), tokenTtl);
        } catch (MailException exception) {
            log.error(
                    "Password-reset email delivery failed for user {}",
                    resetEmail.userId(),
                    exception);
        }
    }

    @Transactional
    public void completePasswordReset(PasswordResetCompletionRequest request) {
        if (request == null || isBlank(request.token())) {
            throw new BusinessRuleViolationException("A password reset token is required");
        }
        if (isBlank(request.newPassword()) || request.newPassword().length() < 8) {
            throw new BusinessRuleViolationException(
                    "Password must be at least 8 characters");
        }

        Instant now = Instant.now();
        PasswordResetToken resetToken = passwordResetTokenDao
                .findValidTokenForUpdate(
                        jwtTokenService.hashToken(request.token()), now)
                .orElseThrow(this::invalidResetToken);
        AppUser user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        appUserDao.save(user);
        passwordResetTokenDao.invalidateUnusedByUserId(user.getId(), now);
        refreshTokenDao.revokeAllByUserId(user.getId(), now);
        identityAuditService.passwordResetCompleted(user.getTenant().getId(), user.getId());
    }

    private ResetEmail prepareResetEmail(PasswordResetRequest request) {
        String tenantSlug = request.tenantSlug().trim().toLowerCase(Locale.ROOT);
        String email = request.email().trim();
        Tenant tenant = tenantDao.findBySlug(tenantSlug)
                .filter(candidate -> "ACTIVE".equals(candidate.getStatus()))
                .orElse(null);
        if (tenant == null) {
            return null;
        }
        AppUser user = appUserDao.findByTenant_IdAndEmailIgnoreCase(tenant.getId(), email)
                .filter(candidate -> "ACTIVE".equals(candidate.getStatus()))
                .orElse(null);
        if (user == null) {
            return null;
        }

        Instant now = Instant.now();
        if (passwordResetTokenDao.existsByUser_IdAndCreatedAtAfter(
                user.getId(), now.minus(REQUEST_COOLDOWN))) {
            return null;
        }

        String rawToken = createRawToken();
        passwordResetTokenDao.invalidateUnusedByUserId(user.getId(), now);

        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUser(user);
        resetToken.setTokenHash(jwtTokenService.hashToken(rawToken));
        resetToken.setExpiresAt(now.plus(tokenTtl));
        passwordResetTokenDao.save(resetToken);
        return new ResetEmail(user.getId(), user.getEmail(), rawToken);
    }

    private void validateRequest(PasswordResetRequest request) {
        if (request == null || isBlank(request.tenantSlug()) || isBlank(request.email())) {
            throw new BusinessRuleViolationException(
                    "Workspace slug and email address are required");
        }
        String email = request.email().trim();
        if (email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new BusinessRuleViolationException("A valid email address is required");
        }
    }

    private String createRawToken() {
        byte[] token = new byte[32];
        SECURE_RANDOM.nextBytes(token);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
    }

    private String createResetUrl(String rawToken) {
        return publicBaseUrl + "/#password-reset?token="
                + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
    }

    private String validatePublicBaseUrl(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("A public application URL is required");
        }
        URI uri = URI.create(value.trim());
        if (!("http".equalsIgnoreCase(uri.getScheme())
                        || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("The public application URL must be an HTTP(S) base URL");
        }
        return value.trim().replaceAll("/+$", "");
    }

    private InvalidCredentialsException invalidResetToken() {
        return new InvalidCredentialsException("Password reset link is invalid or expired");
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record ResetEmail(UUID userId, String email, String rawToken) {}
}
