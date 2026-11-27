package com.example.JEE.dao;

import com.example.JEE.entity.Invoice;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceDao extends JpaRepository<Invoice, UUID> {
    List<Invoice> findAllByTenant_IdOrderByCreatedAtDesc(UUID tenantId);
    List<Invoice> findAllByTenant_IdAndCustomer_IdOrderByCreatedAtDesc(UUID tenantId, UUID customerId);
    List<Invoice> findAllByTenant_IdAndStatus(UUID tenantId, String status);
    Optional<Invoice> findByTenant_IdAndId(UUID tenantId, UUID id);
    Optional<Invoice> findBySubscription_IdAndPeriodStartAndPeriodEnd(UUID subscriptionId, Instant periodStart, Instant periodEnd);
    List<Invoice> findAllBySubscription_IdOrderByPeriodStartAsc(UUID subscriptionId);
    boolean existsByTenant_IdAndInvoiceNumber(UUID tenantId, String invoiceNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.status = :status and i.dueDate <= :now")
    List<Invoice> findDueForStatusForUpdate(
            @Param("status") String status,
            @Param("now") Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.tenant.id = :tenantId and i.id = :invoiceId")
    Optional<Invoice> findByTenantIdAndInvoiceIdForUpdate(
            @Param("tenantId") UUID tenantId,
            @Param("invoiceId") UUID invoiceId);
}
