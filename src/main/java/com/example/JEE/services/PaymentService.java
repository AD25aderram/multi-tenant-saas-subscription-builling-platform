package com.example.JEE.services;

import com.example.JEE.dto.PaymentAttemptResponse;
import com.example.JEE.integration.stripe.StripeGateway;
import com.example.JEE.integration.stripe.StripeGateway.CheckoutRequest;
import com.example.JEE.integration.stripe.StripeGateway.CheckoutSession;
import com.example.JEE.integration.stripe.StripeIntegrationException;
import com.example.JEE.integration.stripe.StripeProperties;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {
    private final PaymentAttemptStore paymentAttemptStore;
    private final StripeConnectService stripeConnectService;
    private final StripeGateway stripeGateway;
    private final CurrentTenantProvider currentTenantProvider;
    private final StripeProperties properties;

    public PaymentService(
            PaymentAttemptStore paymentAttemptStore,
            StripeConnectService stripeConnectService,
            StripeGateway stripeGateway,
            CurrentTenantProvider currentTenantProvider,
            StripeProperties properties) {
        this.paymentAttemptStore = paymentAttemptStore;
        this.stripeConnectService = stripeConnectService;
        this.stripeGateway = stripeGateway;
        this.currentTenantProvider = currentTenantProvider;
        this.properties = properties;
    }

    public PaymentAttemptResponse createPaymentAttempt(UUID invoiceId) {
        return createPaymentAttempt(
                currentTenantProvider.requireCurrentTenantId(), invoiceId);
    }

    PaymentAttemptResponse createPaymentAttemptForTenant(
            UUID tenantId, UUID invoiceId) {
        if (tenantId == null) {
            throw new BusinessRuleViolationException("A tenant is required");
        }
        return createPaymentAttempt(tenantId, invoiceId);
    }

    private PaymentAttemptResponse createPaymentAttempt(UUID tenantId, UUID invoiceId) {
        if (invoiceId == null) {
            throw new BusinessRuleViolationException("An invoice is required");
        }
        requireConfiguredUrl(properties.checkoutSuccessUrl(), "Checkout success URL");
        requireConfiguredUrl(properties.checkoutCancelUrl(), "Checkout cancel URL");
        String connectedAccountId =
                stripeConnectService.requireReadyAccountForPayments(tenantId);
        PaymentAttemptStore.CheckoutAttempt attempt =
                paymentAttemptStore.reserve(tenantId, invoiceId);

        if (attempt.checkoutUrl() != null && attempt.expiresAt() != null) {
            return response(attempt);
        }

        CheckoutSession session = stripeGateway.createCheckoutSession(
                connectedAccountId,
                new CheckoutRequest(
                        attempt.invoiceId().toString(),
                        attempt.invoiceNumber(),
                        attempt.paymentId().toString(),
                        attempt.customerEmail(),
                        attempt.amountMinor(),
                        attempt.currency(),
                        properties.checkoutSuccessUrl(),
                        properties.checkoutCancelUrl()),
                attempt.idempotencyKey());
        if (session == null || session.id() == null || session.url() == null
                || session.expiresAt() == null) {
            throw new StripeIntegrationException(
                    "Stripe returned an incomplete Checkout Session");
        }
        paymentAttemptStore.attachCheckoutSession(tenantId, attempt.paymentId(), session);
        return new PaymentAttemptResponse(
                attempt.paymentId(),
                attempt.invoiceId(),
                attempt.attemptNumber(),
                "PENDING",
                session.url(),
                session.expiresAt());
    }

    private PaymentAttemptResponse response(
            PaymentAttemptStore.CheckoutAttempt attempt) {
        return new PaymentAttemptResponse(
                attempt.paymentId(),
                attempt.invoiceId(),
                attempt.attemptNumber(),
                "PENDING",
                attempt.checkoutUrl(),
                attempt.expiresAt());
    }

    private void requireConfiguredUrl(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new StripeIntegrationException("Stripe " + name + " is not configured");
        }
    }
}
