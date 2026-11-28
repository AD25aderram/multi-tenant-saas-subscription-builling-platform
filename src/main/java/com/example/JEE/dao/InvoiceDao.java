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

    @Query("""
            select i.tenant.id as tenantId, i.id as invoiceId
            from Invoice i
            join i.tenant tenant
            join tenant.paymentAccount account
            where i.status = 'OPEN'
              and i.totalMinor > 0
              and account.onboardingStatus = 'COMPLETE'
              and account.chargesEnabled = true
              and not exists (
                  select n.id from Notification n
                  where n.invoice.id = i.id and n.type = 'PAYMENT_LINK'
              )
            order by i.createdAt
            """)
    List<PaymentLinkCandidate> findOpenInvoicesAwaitingPaymentLink();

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

    interface PaymentLinkCandidate {
        UUID getTenantId();
        UUID getInvoiceId();
    }
}
