package com.example.JEE.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.JEE.dao.InvoiceDao;
import com.example.JEE.dao.PaymentDao;
import com.example.JEE.entity.Customer;
import com.example.JEE.entity.Invoice;
import com.example.JEE.entity.Payment;
import com.example.JEE.entity.Tenant;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentAttemptStoreTest {
    @Mock
    private InvoiceDao invoiceDao;

    @Mock
    private PaymentDao paymentDao;

    private PaymentAttemptStore store;
    private Invoice invoice;
    private Payment latestPayment;

    @BeforeEach
    void setUp() {
        store = new PaymentAttemptStore(invoiceDao, paymentDao);

        Tenant tenant = new Tenant();
        tenant.setId(UUID.randomUUID());
        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setTenant(tenant);
        customer.setEmail("customer@example.com");

        invoice = new Invoice();
        invoice.setId(UUID.randomUUID());
        invoice.setTenant(tenant);
        invoice.setCustomer(customer);
        invoice.setInvoiceNumber("INV-test");
        invoice.setStatus("OPEN");
        invoice.setTotalMinor(2500);
        invoice.setCurrency("USD");

        when(invoiceDao.findByTenantIdAndInvoiceIdForUpdate(
                tenant.getId(), invoice.getId())).thenReturn(Optional.of(invoice));
        when(paymentDao.findFirstByTenant_IdAndInvoice_IdOrderByAttemptNumberDesc(
                tenant.getId(), invoice.getId()))
                .thenAnswer(invocation -> Optional.ofNullable(latestPayment));
        when(paymentDao.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            latestPayment = invocation.getArgument(0);
            if (latestPayment.getId() == null) {
                latestPayment.setId(UUID.randomUUID());
            }
            return latestPayment;
        });
    }

    @Test
    void reusesAnIncompleteAttemptAndItsIdempotencyKeyOnRetry() {
        PaymentAttemptStore.CheckoutAttempt first =
                store.reserve(invoice.getTenant().getId(), invoice.getId());
        PaymentAttemptStore.CheckoutAttempt retry =
                store.reserve(invoice.getTenant().getId(), invoice.getId());

        assertNotNull(first.paymentId());
        assertEquals(first.paymentId(), retry.paymentId());
        assertEquals(first.idempotencyKey(), retry.idempotencyKey());
        assertEquals(1, retry.attemptNumber());
        assertNull(retry.stripeCheckoutSessionId());
        verify(paymentDao, times(1)).saveAndFlush(any(Payment.class));
    }

    @Test
    void expiredPendingAttemptIsMarkedExpiredBeforeCreatingAnotherAttempt() {
        Payment expired = new Payment();
        expired.setId(UUID.randomUUID());
        expired.setTenant(invoice.getTenant());
        expired.setInvoice(invoice);
        expired.setAttemptNumber(1);
        expired.setAmountMinor(invoice.getTotalMinor());
        expired.setCurrency(invoice.getCurrency());
        expired.setStatus("PENDING");
        expired.setIdempotencyKey("checkout-old");
        expired.setExpiresAt(Instant.now().minusSeconds(1));
        latestPayment = expired;

        PaymentAttemptStore.CheckoutAttempt retry =
                store.reserve(invoice.getTenant().getId(), invoice.getId());

        assertEquals("EXPIRED", expired.getStatus());
        assertEquals(2, retry.attemptNumber());
        assertNotEquals(expired.getId(), retry.paymentId());
        verify(paymentDao).save(expired);
    }
}
