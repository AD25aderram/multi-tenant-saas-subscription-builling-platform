package com.example.JEE.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.JEE.dto.PaymentAttemptResponse;
import com.example.JEE.integration.stripe.StripeGateway;
import com.example.JEE.integration.stripe.StripeGateway.CheckoutRequest;
import com.example.JEE.integration.stripe.StripeGateway.CheckoutSession;
import com.example.JEE.integration.stripe.StripeProperties;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {
    @Mock
    private PaymentAttemptStore paymentAttemptStore;

    @Mock
    private StripeConnectService stripeConnectService;

    @Mock
    private StripeGateway stripeGateway;

    @Mock
    private CurrentTenantProvider currentTenantProvider;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID invoiceId = UUID.randomUUID();
    private final UUID paymentId = UUID.randomUUID();
    private final Instant expiration = Instant.now().plusSeconds(3600);

    private PaymentService paymentService;
    private PaymentAttemptStore.CheckoutAttempt incompleteAttempt;

    @BeforeEach
    void setUp() {
        StripeProperties properties = new StripeProperties(
                "sk_test_x",
                "https://api.stripe.com",
                "https://example.com/connect/return",
                "https://example.com/connect/refresh",
                "https://example.com/payment/success?session_id={CHECKOUT_SESSION_ID}",
                "https://example.com/payment/cancel",
                "2026-11-18.endive");
        paymentService = new PaymentService(
                paymentAttemptStore,
                stripeConnectService,
                stripeGateway,
                currentTenantProvider,
                properties);

        incompleteAttempt = new PaymentAttemptStore.CheckoutAttempt(
                paymentId,
                invoiceId,
                1,
                2500,
                "USD",
                "checkout-stable-key",
                null,
                null,
                null,
                "INV-001",
                "customer@example.com");
        when(currentTenantProvider.requireCurrentTenantId()).thenReturn(tenantId);
        when(stripeConnectService.requireReadyAccountForPayments(tenantId))
                .thenReturn("acct_connected");
        when(paymentAttemptStore.reserve(tenantId, invoiceId)).thenReturn(incompleteAttempt);
    }

    @Test
    void returnsCheckoutUrlForLaterDeliveryAndRetriesWithSameStripeKey() {
        CheckoutSession session = new CheckoutSession(
                "cs_test_123", "https://checkout.stripe.test/session", expiration);
        when(stripeGateway.createCheckoutSession(
                eq("acct_connected"), any(CheckoutRequest.class), eq("checkout-stable-key")))
                .thenReturn(session);

        PaymentAttemptResponse first = paymentService.createPaymentAttempt(invoiceId);
        PaymentAttemptResponse retry = paymentService.createPaymentAttempt(invoiceId);

        assertEquals(session.url(), first.checkoutUrl());
        assertEquals(session.url(), retry.checkoutUrl());
        assertEquals(paymentId, first.paymentId());
        assertEquals(expiration, first.expiresAt());

        ArgumentCaptor<String> idempotencyKeys = ArgumentCaptor.forClass(String.class);
        verify(stripeGateway, times(2)).createCheckoutSession(
                eq("acct_connected"), any(CheckoutRequest.class), idempotencyKeys.capture());
        assertEquals(
                java.util.List.of("checkout-stable-key", "checkout-stable-key"),
                idempotencyKeys.getAllValues());
        verify(paymentAttemptStore, times(2)).reserve(tenantId, invoiceId);
        verify(paymentAttemptStore, times(2))
                .attachCheckoutSession(tenantId, paymentId, session);
    }

    @Test
    void returnsAnExistingCheckoutLinkWithoutCreatingAnotherSession() {
        PaymentAttemptStore.CheckoutAttempt existingAttempt =
                new PaymentAttemptStore.CheckoutAttempt(
                        paymentId,
                        invoiceId,
                        1,
                        2500,
                        "USD",
                        "checkout-stable-key",
                        "cs_test_existing",
                        "https://checkout.stripe.test/existing",
                        expiration,
                        "INV-001",
                        "customer@example.com");
        when(paymentAttemptStore.reserve(tenantId, invoiceId)).thenReturn(existingAttempt);

        PaymentAttemptResponse response = paymentService.createPaymentAttempt(invoiceId);

        assertEquals(existingAttempt.checkoutUrl(), response.checkoutUrl());
        verify(stripeGateway, times(0)).createCheckoutSession(
                eq("acct_connected"), any(CheckoutRequest.class), any());
    }
}
