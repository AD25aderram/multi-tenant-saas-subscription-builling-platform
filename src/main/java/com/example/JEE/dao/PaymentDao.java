package com.example.JEE.dao;

import com.example.JEE.entity.Payment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentDao extends JpaRepository<Payment, UUID> {
    List<Payment> findAllByTenant_IdAndInvoice_IdOrderByAttemptNumberDesc(UUID tenantId, UUID invoiceId);
    Optional<Payment> findByTenant_IdAndId(UUID tenantId, UUID id);
    Optional<Payment> findByStripeCheckoutSessionId(String sessionId);
    Optional<Payment> findByStripePaymentIntentId(String paymentIntentId);
    Optional<Payment> findFirstByInvoice_IdOrderByAttemptNumberDesc(UUID invoiceId);
    boolean existsByInvoice_IdAndStatus(UUID invoiceId, String status);
}
