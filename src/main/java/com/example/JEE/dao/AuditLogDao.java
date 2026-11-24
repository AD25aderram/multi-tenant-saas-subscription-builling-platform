package com.example.JEE.dao;

import com.example.JEE.entity.AuditLog;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogDao extends JpaRepository<AuditLog, UUID> {
    List<AuditLog> findAllByTenant_IdOrderByCreatedAtDesc(UUID tenantId);
    List<AuditLog> findAllByTenant_IdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(UUID tenantId, String entityType, UUID entityId);
}
