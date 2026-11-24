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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.JEE.dto.TenantSignUpRequest;
import com.example.JEE.dto.TenantSignUpResult;

@Service
public class TenantSignUpService {
    private static final String TENANT_ADMIN_ROLE = "TENANT_ADMIN";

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
        if (tenantDao.existsBySlug(request.tenantSlug())) {
            throw new BusinessConflictException("A tenant with this slug already exists");
        }

        Role adminRole = roleDao.findByName(TENANT_ADMIN_ROLE)
                .orElseThrow(() -> new BusinessResourceNotFoundException(
                        "Required role is not configured: " + TENANT_ADMIN_ROLE));

        Tenant tenant = new Tenant();
        tenant.setName(request.tenantName());
        tenant.setSlug(request.tenantSlug());
        tenant.setEmail(request.tenantEmail());
        tenant.setCountry(request.country());
        tenant.setCurrency(request.currency());
        tenant.setTimezone(request.timezone());
        tenant = tenantDao.save(tenant);

        AppUser admin = new AppUser();
        admin.setTenant(tenant);
        admin.setEmail(request.adminEmail());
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
        paymentAccount.setStripeAccountId(request.stripeAccountId());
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
        requireText(request.stripeAccountId(), "Stripe account ID");
    }

    private void requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleViolationException(fieldName + " is required");
        }
    }

    
}
