package com.example.JEE.dao;

import com.example.JEE.entity.Payment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentDao extends JpaRepository<Payment, UUID> {
    List<Payment> findAllByTenantIdAndInvoiceIdOrderByAttemptNumberDesc(UUID tenantId, UUID invoiceId);
    Optional<Payment> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<Payment> findByStripeCheckoutSessionId(String sessionId);
    Optional<Payment> findByStripePaymentIntentId(String paymentIntentId);
    Optional<Payment> findFirstByInvoiceIdOrderByAttemptNumberDesc(UUID invoiceId);
    boolean existsByInvoiceIdAndStatus(UUID invoiceId, String status);
}
