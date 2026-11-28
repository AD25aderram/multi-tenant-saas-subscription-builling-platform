package com.example.JEE.services;

import com.example.JEE.dao.AppUserDao;
import com.example.JEE.dao.AuditLogDao;
import com.example.JEE.dao.TenantDao;
import com.example.JEE.dto.AuditLogPageResponse;
import com.example.JEE.dto.AuditLogResponse;
import com.example.JEE.entity.AuditLog;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final String HIDDEN_AUDIT_ACTION = "REFRESH_TOKEN_ROTATED";

    private final AuditLogDao auditLogDao;
    private final TenantDao tenantDao;
    private final AppUserDao appUserDao;
    private final CurrentTenantProvider currentTenantProvider;

    public AuditService(
            AuditLogDao auditLogDao,
            TenantDao tenantDao,
            AppUserDao appUserDao,
            CurrentTenantProvider currentTenantProvider) {
        this.auditLogDao = auditLogDao;
        this.tenantDao = tenantDao;
        this.appUserDao = appUserDao;
        this.currentTenantProvider = currentTenantProvider;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordUserAction(String action, String entityType, UUID entityId) {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        UUID userId = currentTenantProvider.requireCurrentUserId();
        record(tenantId, userId, action, entityType, entityId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSystemAction(
            UUID tenantId, String action, String entityType, UUID entityId) {
        record(tenantId, null, action, entityType, entityId);
    }

    @Transactional(readOnly = true)
    public AuditLogPageResponse listTenantLogs(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BusinessRuleViolationException(
                    "Page must be non-negative and size must be between 1 and " + MAX_PAGE_SIZE);
        }

        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Page<AuditLog> logs = auditLogDao
                .findAllByTenant_IdAndActionNotOrderByCreatedAtDesc(
                        tenantId, HIDDEN_AUDIT_ACTION, PageRequest.of(page, size));
        List<AuditLogResponse> entries = logs.getContent().stream()
                .map(log -> new AuditLogResponse(
                        log.getId(),
                        log.getCreatedAt(),
                        log.getUser() == null ? null : log.getUser().getEmail(),
                        log.getAction(),
                        log.getEntityType(),
                        log.getEntityId(),
                        log.getBeforeState(),
                        log.getAfterState()))
                .toList();
        return new AuditLogPageResponse(
                entries,
                logs.getNumber(),
                logs.getSize(),
                logs.getTotalElements(),
                logs.getTotalPages());
    }

    private void record(
            UUID tenantId, UUID userId, String action, String entityType, UUID entityId) {
        AuditLog auditLog = new AuditLog();
        auditLog.setTenant(tenantDao.getReferenceById(tenantId));
        if (userId != null) {
            auditLog.setUser(appUserDao.getReferenceById(userId));
        }
        auditLog.setAction(action);
        auditLog.setEntityType(entityType);
        auditLog.setEntityId(entityId);
        auditLogDao.save(auditLog);
    }
}
