package com.example.JEE.dao;

import com.example.JEE.entity.AuditLog;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogDao extends JpaRepository<AuditLog, UUID> {
    List<AuditLog> findAllByTenant_IdOrderByCreatedAtDesc(UUID tenantId);
    Page<AuditLog> findAllByTenant_IdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
    Page<AuditLog> findAllByTenant_IdAndActionNotOrderByCreatedAtDesc(
            UUID tenantId, String action, Pageable pageable);
    List<AuditLog> findAllByTenant_IdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(UUID tenantId, String entityType, UUID entityId);
}
