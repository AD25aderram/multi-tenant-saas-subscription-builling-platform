package com.example.JEE.dao;

import com.example.JEE.entity.Invoice;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceDao extends JpaRepository<Invoice, UUID> {
    List<Invoice> findAllByTenant_IdAndCustomer_IdOrderByCreatedAtDesc(UUID tenantId, UUID customerId);
    List<Invoice> findAllByTenant_IdAndStatus(UUID tenantId, String status);
    Optional<Invoice> findByTenant_IdAndId(UUID tenantId, UUID id);
    Optional<Invoice> findBySubscription_IdAndPeriodStartAndPeriodEnd(UUID subscriptionId, Instant periodStart, Instant periodEnd);
    List<Invoice> findAllByStatusInAndDueDateBefore(List<String> statuses, Instant dueDate);
    boolean existsByTenant_IdAndInvoiceNumber(UUID tenantId, String invoiceNumber);
}
