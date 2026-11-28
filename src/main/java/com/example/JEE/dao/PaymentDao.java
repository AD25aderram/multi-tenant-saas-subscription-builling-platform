package com.example.JEE.dao;

import com.example.JEE.entity.Payment;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentDao extends JpaRepository<Payment, UUID> {
    List<Payment> findAllByTenant_IdAndInvoice_IdOrderByAttemptNumberDesc(UUID tenantId, UUID invoiceId);
    Optional<Payment> findByTenant_IdAndId(UUID tenantId, UUID id);
    Optional<Payment> findByStripeCheckoutSessionId(String sessionId);
    Optional<Payment> findByStripePaymentIntentId(String paymentIntentId);
    Optional<Payment> findFirstByTenant_IdAndInvoice_IdOrderByAttemptNumberDesc(
            UUID tenantId, UUID invoiceId);
    boolean existsByInvoice_IdAndStatus(UUID invoiceId, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.tenant.id = :tenantId and p.id = :paymentId")
    Optional<Payment> findByTenantIdAndPaymentIdForUpdate(
            @Param("tenantId") UUID tenantId,
            @Param("paymentId") UUID paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.stripeCheckoutSessionId = :sessionId")
    Optional<Payment> findByStripeCheckoutSessionIdForUpdate(
            @Param("sessionId") String sessionId);
}
