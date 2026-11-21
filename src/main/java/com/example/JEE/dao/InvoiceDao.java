package com.example.JEE.dao;

import com.example.JEE.entity.Invoice;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceDao extends JpaRepository<Invoice, UUID> {
    List<Invoice> findAllByTenantIdAndCustomerIdOrderByCreatedAtDesc(UUID tenantId, UUID customerId);
    List<Invoice> findAllByTenantIdAndStatus(UUID tenantId, String status);
    Optional<Invoice> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<Invoice> findBySubscriptionIdAndPeriodStartAndPeriodEnd(UUID subscriptionId, Instant periodStart, Instant periodEnd);
    List<Invoice> findAllByStatusInAndDueDateBefore(List<String> statuses, Instant dueDate);
    boolean existsByTenantIdAndInvoiceNumber(UUID tenantId, String invoiceNumber);
}
