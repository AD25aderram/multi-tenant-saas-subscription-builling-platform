package com.example.JEE.services;

import com.example.JEE.dao.InvoiceDao;
import com.example.JEE.dao.PaymentDao;
import com.example.JEE.entity.Invoice;
import com.example.JEE.entity.Payment;
import com.example.JEE.integration.stripe.StripeGateway.CheckoutSession;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentAttemptStore {
    private final InvoiceDao invoiceDao;
    private final PaymentDao paymentDao;

    public PaymentAttemptStore(InvoiceDao invoiceDao, PaymentDao paymentDao) {
        this.invoiceDao = invoiceDao;
        this.paymentDao = paymentDao;
    }

    @Transactional
    public CheckoutAttempt reserve(UUID tenantId, UUID invoiceId) {
        Invoice invoice = invoiceDao.findByTenantIdAndInvoiceIdForUpdate(
                        tenantId, invoiceId)
                .orElseThrow(() -> new BusinessResourceNotFoundException(
                        "Invoice was not found"));
        if (!"OPEN".equals(invoice.getStatus()) && !"OVERDUE".equals(invoice.getStatus())) {
            throw new BusinessRuleViolationException(
                    "Only unpaid open or overdue invoices can be paid");
        }
        if (invoice.getTotalMinor() <= 0) {
            throw new BusinessRuleViolationException(
                    "A payment attempt requires an invoice amount greater than zero");
        }

        Payment latest = paymentDao
                .findFirstByTenant_IdAndInvoice_IdOrderByAttemptNumberDesc(tenantId, invoiceId)
                .orElse(null);
        Instant now = Instant.now();
        if (latest != null && "SUCCEEDED".equals(latest.getStatus())) {
            throw new BusinessRuleViolationException(
                    "The invoice already has a successful payment");
        }
        if (latest != null && "PENDING".equals(latest.getStatus())) {
            if (latest.getExpiresAt() == null || latest.getExpiresAt().isAfter(now)) {
                return attempt(latest, invoice);
            }
            latest.setStatus("EXPIRED");
            paymentDao.save(latest);
        }

        Payment payment = new Payment();
        payment.setTenant(invoice.getTenant());
        payment.setInvoice(invoice);
        payment.setAttemptNumber(latest == null ? 1 : latest.getAttemptNumber() + 1);
        payment.setAmountMinor(invoice.getTotalMinor());
        payment.setCurrency(invoice.getCurrency().trim());
        payment.setStatus("PENDING");
        payment.setIdempotencyKey("checkout-" + UUID.randomUUID());
        payment = paymentDao.saveAndFlush(payment);
        return attempt(payment, invoice);
    }

    @Transactional
    public void attachCheckoutSession(
            UUID tenantId, UUID paymentId, CheckoutSession session) {
        Payment payment = paymentDao.findByTenantIdAndPaymentIdForUpdate(tenantId, paymentId)
                .orElseThrow(() -> new BusinessResourceNotFoundException(
                        "Payment attempt was not found"));
        if (!"PENDING".equals(payment.getStatus())) {
            throw new BusinessRuleViolationException(
                    "Checkout can only be attached to a pending payment attempt");
        }
        if (payment.getStripeCheckoutSessionId() != null
                && !payment.getStripeCheckoutSessionId().equals(session.id())) {
            throw new BusinessRuleViolationException(
                    "Payment attempt already has a different Checkout Session");
        }
        payment.setStripeCheckoutSessionId(session.id());
        payment.setCheckoutUrl(session.url());
        payment.setExpiresAt(session.expiresAt());
        paymentDao.save(payment);
    }

    private CheckoutAttempt attempt(Payment payment, Invoice invoice) {
        return new CheckoutAttempt(
                payment.getId(),
                payment.getInvoice().getId(),
                payment.getAttemptNumber(),
                payment.getAmountMinor(),
                payment.getCurrency(),
                payment.getIdempotencyKey(),
                payment.getStripeCheckoutSessionId(),
                payment.getCheckoutUrl(),
                payment.getExpiresAt(),
                invoice.getInvoiceNumber(),
                invoice.getCustomer().getEmail());
    }

    public record CheckoutAttempt(
            UUID paymentId,
            UUID invoiceId,
            int attemptNumber,
            long amountMinor,
            String currency,
            String idempotencyKey,
            String stripeCheckoutSessionId,
            String checkoutUrl,
            Instant expiresAt,
            String invoiceNumber,
            String customerEmail) {}
}
