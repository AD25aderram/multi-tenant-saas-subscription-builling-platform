package com.example.JEE.services;

import com.example.JEE.dao.AppUserDao;
import com.example.JEE.dao.TenantDao;
import com.example.JEE.dao.UserRoleDao;
import com.example.JEE.dto.UserSignInRequest;
import com.example.JEE.dto.UserSignInResponse;
import com.example.JEE.entity.AppUser;
import com.example.JEE.entity.Tenant;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import com.example.JEE.services.exception.InvalidCredentialsException;
import java.util.List;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserSingInService {
    private final AppUserDao userDao;
    private final TenantDao tenantDao;
    private final UserRoleDao userRoleDao;
    private final PasswordEncoder passwordEncoder;

    public UserSingInService(
            AppUserDao userDao,
            TenantDao tenantDao,
            UserRoleDao userRoleDao,
            PasswordEncoder passwordEncoder) {
        this.userDao = userDao;
        this.tenantDao = tenantDao;
        this.userRoleDao = userRoleDao;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserSignInResponse signIn(UserSignInRequest request) {
        validate(request);

        Tenant tenant = tenantDao.findBySlug(request.tenantSlug())
                .filter(candidate -> "ACTIVE".equals(candidate.getStatus()))
                .orElseThrow(this::invalidCredentials);
        AppUser user = userDao.findByTenant_IdAndEmailIgnoreCase(
                        tenant.getId(), request.email().trim().toLowerCase(Locale.ROOT))
                .filter(candidate -> "ACTIVE".equals(candidate.getStatus()))
                .filter(candidate -> passwordEncoder.matches(
                        request.password(), candidate.getPasswordHash()))
                .orElseThrow(this::invalidCredentials);

        List<String> roles = userRoleDao.findAllByUser_Id(user.getId()).stream()
                .map(userRole -> userRole.getRole().getName())
                .sorted()
                .toList();
        if (roles.isEmpty()) {
            throw invalidCredentials();
        }

        return new UserSignInResponse(user.getId(), roles.get(0));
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
