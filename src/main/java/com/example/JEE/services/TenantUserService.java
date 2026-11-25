package com.example.JEE.services;

import com.example.JEE.dao.AppUserDao;
import com.example.JEE.dao.AuditLogDao;
import com.example.JEE.dao.RoleDao;
import com.example.JEE.dao.TenantDao;
import com.example.JEE.dao.UserRoleDao;
import com.example.JEE.dto.CreateTenantUserRequest;
import com.example.JEE.dto.CreateTenantUserResult;
import com.example.JEE.entity.AppUser;
import com.example.JEE.entity.AuditLog;
import com.example.JEE.entity.Role;
import com.example.JEE.entity.Tenant;
import com.example.JEE.entity.UserRole;
import com.example.JEE.entity.UserRoleId;
import com.example.JEE.services.exception.BusinessConflictException;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantUserService {
    private static final Set<String> ASSIGNABLE_ROLES =
            Set.of("TENANT_MANAGER", "TENANT_ACCOUNTANT");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final AppUserDao appUserDao;
    private final AuditLogDao auditLogDao;
    private final RoleDao roleDao;
    private final TenantDao tenantDao;
    private final UserRoleDao userRoleDao;
    private final CurrentTenantProvider currentTenantProvider;
    private final PasswordEncoder passwordEncoder;

    public TenantUserService(
            AppUserDao appUserDao,
            AuditLogDao auditLogDao,
            RoleDao roleDao,
            TenantDao tenantDao,
            UserRoleDao userRoleDao,
            CurrentTenantProvider currentTenantProvider,
            PasswordEncoder passwordEncoder) {
        this.appUserDao = appUserDao;
        this.auditLogDao = auditLogDao;
        this.roleDao = roleDao;
        this.tenantDao = tenantDao;
        this.userRoleDao = userRoleDao;
        this.currentTenantProvider = currentTenantProvider;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public CreateTenantUserResult createUser(CreateTenantUserRequest request) {
        validate(request);

        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        UUID creatorId = currentTenantProvider.requireCurrentUserId();
        Tenant tenant = tenantDao.findById(tenantId)
                .orElseThrow(() -> new BusinessResourceNotFoundException("Tenant was not found"));
        AppUser creator = appUserDao.findByTenant_IdAndId(tenantId, creatorId)
                .orElseThrow(() -> new BusinessResourceNotFoundException(
                        "Authenticated tenant administrator was not found"));

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String roleName = request.role().trim().toUpperCase(Locale.ROOT);
        if (appUserDao.existsByTenant_IdAndEmailIgnoreCase(tenantId, email)) {
            throw new BusinessConflictException("A user with this email already exists in the tenant");
        }

        Role role = roleDao.findByName(roleName)
                .orElseThrow(() -> new BusinessRuleViolationException("Role is not assignable"));

        AppUser user = new AppUser();
        user.setTenant(tenant);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user = appUserDao.save(user);

        UserRole userRole = new UserRole();
        userRole.setId(new UserRoleId());
        userRole.getId().setUserId(user.getId());
        userRole.getId().setRoleId(role.getId());
        userRole.setUser(user);
        userRole.setRole(role);
        userRoleDao.save(userRole);

        AuditLog auditLog = new AuditLog();
        auditLog.setTenant(tenant);
        auditLog.setUser(creator);
        auditLog.setAction("TENANT_USER_CREATED");
        auditLog.setEntityType("AppUser");
        auditLog.setEntityId(user.getId());
        auditLog.setAfterState("{\"role\":\"" + roleName + "\"}");
        auditLogDao.save(auditLog);

        return new CreateTenantUserResult(user.getId(), email, roleName);
    }

    private void validate(CreateTenantUserRequest request) {
        if (request == null || isBlank(request.email()) || isBlank(request.password())
                || isBlank(request.role())) {
            throw new BusinessRuleViolationException("Email, password, and role are required");
        }
        String email = request.email().trim();
        if (email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new BusinessRuleViolationException("A valid email address is required");
        }
        if (request.password().length() < 8) {
            throw new BusinessRuleViolationException("Password must be at least 8 characters");
        }
        if (!ASSIGNABLE_ROLES.contains(request.role().trim().toUpperCase(Locale.ROOT))) {
            throw new BusinessRuleViolationException(
                    "Role must be TENANT_MANAGER or TENANT_ACCOUNTANT");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
