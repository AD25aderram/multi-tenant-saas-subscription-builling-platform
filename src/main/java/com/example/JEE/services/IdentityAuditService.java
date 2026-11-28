package com.example.JEE.services;

import com.example.JEE.dao.AppUserDao;
import com.example.JEE.dao.AuditLogDao;
import com.example.JEE.dao.TenantDao;
import com.example.JEE.entity.AuditLog;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityAuditService {
    private final AuditLogDao auditLogDao;
    private final TenantDao tenantDao;
    private final AppUserDao appUserDao;

    public IdentityAuditService(
            AuditLogDao auditLogDao,
            TenantDao tenantDao,
            AppUserDao appUserDao) {
        this.auditLogDao = auditLogDao;
        this.tenantDao = tenantDao;
        this.appUserDao = appUserDao;
    }

    @Transactional
    public void userSignedIn(UUID tenantId, UUID userId) {
        recordUserEvent(tenantId, userId, "USER_SIGNED_IN", "{\"outcome\":\"SUCCESS\"}");
    }

    @Transactional
    public void userLoggedOut(UUID tenantId, UUID userId) {
        recordUserEvent(tenantId, userId, "USER_LOGGED_OUT", "{\"outcome\":\"SUCCESS\"}");
    }

    @Transactional
    public void passwordResetCompleted(UUID tenantId, UUID userId) {
        recordUserEvent(tenantId, userId, "PASSWORD_RESET_COMPLETED", "{\"outcome\":\"SUCCESS\"}");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void signInFailed(UUID tenantId) {
        AuditLog auditLog = new AuditLog();
        auditLog.setTenant(tenantDao.getReferenceById(tenantId));
        auditLog.setAction("SIGN_IN_FAILED");
        auditLog.setEntityType("AuthenticationAttempt");
        auditLog.setAfterState("{\"outcome\":\"FAILURE\",\"reason\":\"INVALID_CREDENTIALS\"}");
        auditLogDao.save(auditLog);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void refreshTokenRejected(UUID tenantId, UUID userId) {
        recordUserEvent(
                tenantId,
                userId,
                "REFRESH_TOKEN_REJECTED",
                "{\"outcome\":\"REJECTED\",\"reason\":\"INVALID_EXPIRED_OR_REUSED\"}");
    }

    private void recordUserEvent(UUID tenantId, UUID userId, String action, String afterState) {
        AuditLog auditLog = new AuditLog();
        auditLog.setTenant(tenantDao.getReferenceById(tenantId));
        auditLog.setUser(appUserDao.getReferenceById(userId));
        auditLog.setAction(action);
        auditLog.setEntityType("AppUser");
        auditLog.setEntityId(userId);
        auditLog.setAfterState(afterState);
        auditLogDao.save(auditLog);
    }
}
