package com.example.JEE.services;

import com.example.JEE.dao.AppUserDao;
import com.example.JEE.dao.AuditLogDao;
import com.example.JEE.dao.RoleDao;
import com.example.JEE.dao.TenantDao;
import com.example.JEE.dao.TenantPaymentAccountDao;
import com.example.JEE.dao.UserRoleDao;
import com.example.JEE.entity.AppUser;
import com.example.JEE.entity.AuditLog;
import com.example.JEE.entity.Role;
import com.example.JEE.entity.Tenant;
import com.example.JEE.entity.TenantPaymentAccount;
import com.example.JEE.entity.UserRole;
import com.example.JEE.entity.UserRoleId;
import com.example.JEE.services.exception.BusinessConflictException;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Currency;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.JEE.dto.TenantSignUpRequest;
import com.example.JEE.dto.TenantSignUpResult;

@Service
public class TenantSignUpService {
    private static final String TENANT_ADMIN_ROLE = "TENANT_ADMIN";
    private static final Pattern SLUG_PATTERN = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final TenantDao tenantDao;
    private final AppUserDao appUserDao;
    private final RoleDao roleDao;
    private final UserRoleDao userRoleDao;
    private final TenantPaymentAccountDao tenantPaymentAccountDao;
    private final AuditLogDao auditLogDao;
    private final PasswordEncoder passwordEncoder;

    public TenantSignUpService(
            TenantDao tenantDao,
            AppUserDao appUserDao,
            RoleDao roleDao,
            UserRoleDao userRoleDao,
            TenantPaymentAccountDao tenantPaymentAccountDao,
            AuditLogDao auditLogDao,
            PasswordEncoder passwordEncoder) {
        this.tenantDao = tenantDao;
        this.appUserDao = appUserDao;
        this.roleDao = roleDao;
        this.userRoleDao = userRoleDao;
        this.tenantPaymentAccountDao = tenantPaymentAccountDao;
        this.auditLogDao = auditLogDao;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public TenantSignUpResult signUp(TenantSignUpRequest request) {
        validate(request);
        String slug = request.tenantSlug().trim().toLowerCase(Locale.ROOT);
        if (tenantDao.existsBySlug(slug)) {
            throw new BusinessConflictException("A tenant with this slug already exists");
        }

        Role adminRole = roleDao.findByName(TENANT_ADMIN_ROLE)
                .orElseThrow(() -> new BusinessResourceNotFoundException(
                        "Required role is not configured: " + TENANT_ADMIN_ROLE));

        Tenant tenant = new Tenant();
        tenant.setName(request.tenantName().trim());
        tenant.setSlug(slug);
        tenant.setEmail(request.tenantEmail().trim().toLowerCase(Locale.ROOT));
        tenant.setCountry(request.country().trim().toUpperCase(Locale.ROOT));
        tenant.setCurrency(request.currency().trim().toUpperCase(Locale.ROOT));
        tenant.setTimezone(request.timezone().trim());
        tenant = tenantDao.save(tenant);

        AppUser admin = new AppUser();
        admin.setTenant(tenant);
        admin.setEmail(request.adminEmail().trim().toLowerCase(Locale.ROOT));
        admin.setPasswordHash(passwordEncoder.encode(request.password()));
        admin = appUserDao.save(admin);

        UserRole userRole = new UserRole();
        userRole.setId(new UserRoleId());
        userRole.getId().setUserId(admin.getId());
        userRole.getId().setRoleId(adminRole.getId());
        userRole.setUser(admin);
        userRole.setRole(adminRole);
        userRoleDao.save(userRole);

        TenantPaymentAccount paymentAccount = new TenantPaymentAccount();
        paymentAccount.setTenant(tenant);
        paymentAccount.setOnboardingStatus("NOT_STARTED");
        tenantPaymentAccountDao.save(paymentAccount);

        AuditLog auditLog = new AuditLog();
        auditLog.setTenant(tenant);
        auditLog.setUser(admin);
        auditLog.setAction("TENANT_REGISTERED");
        auditLog.setEntityType("Tenant");
        auditLog.setEntityId(tenant.getId());
        auditLog.setAfterState("{\"adminUserId\":\"" + admin.getId() + "\"}");
        auditLogDao.save(auditLog);

        return new TenantSignUpResult(tenant.getId(), admin.getId());
    }

    private void validate(TenantSignUpRequest request) {
        if (request == null) {
            throw new BusinessRuleViolationException("Signup request is required");
        }
        requireText(request.tenantName(), "Tenant name");
        requireText(request.tenantSlug(), "Tenant slug");
        requireText(request.tenantEmail(), "Tenant email");
        requireText(request.country(), "Country");
        requireText(request.currency(), "Currency");
        requireText(request.timezone(), "Timezone");
        requireText(request.adminEmail(), "Admin email");
        requireText(request.password(), "Password");
        if (request.password().length() < 8) {
            throw new BusinessRuleViolationException("Password must be at least 8 characters");
        }
        requireMaxLength(request.tenantName().trim(), 150, "Tenant name");
        requireMaxLength(request.tenantSlug().trim(), 63, "Tenant slug");
        requireMaxLength(request.tenantEmail().trim(), 254, "Tenant email");
        requireMaxLength(request.adminEmail().trim(), 254, "Admin email");
        requireMaxLength(request.timezone().trim(), 50, "Timezone");
        if (!SLUG_PATTERN.matcher(request.tenantSlug().trim().toLowerCase(Locale.ROOT)).matches()) {
            throw new BusinessRuleViolationException(
                    "Tenant slug may contain lowercase letters, numbers, and single hyphens");
        }
        if (!EMAIL_PATTERN.matcher(request.tenantEmail().trim()).matches()
                || !EMAIL_PATTERN.matcher(request.adminEmail().trim()).matches()) {
            throw new BusinessRuleViolationException("A valid tenant and admin email are required");
        }
        String country = request.country().trim();
        if (!country.matches("[A-Za-z]{2}")) {
            throw new BusinessRuleViolationException("Country must be a two-letter ISO code");
        }
        String currency = request.currency().trim().toUpperCase(Locale.ROOT);
        try {
            Currency.getInstance(currency);
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleViolationException("Currency must be a supported three-letter code");
        }
        try {
            ZoneId.of(request.timezone().trim());
        } catch (DateTimeException exception) {
            throw new BusinessRuleViolationException("Timezone must be a valid IANA timezone");
        }
    }

    private void requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleViolationException(fieldName + " is required");
        }
    }

    private void requireMaxLength(String value, int maxLength, String fieldName) {
        if (value.length() > maxLength) {
            throw new BusinessRuleViolationException(
                    fieldName + " must be no longer than " + maxLength + " characters");
        }
    }
}
