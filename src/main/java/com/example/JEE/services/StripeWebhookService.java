package com.example.JEE.services;

import com.example.JEE.dao.PaymentDao;
import com.example.JEE.dao.ProcessedWebhookEventDao;
import com.example.JEE.entity.Invoice;
import com.example.JEE.entity.Payment;
import com.example.JEE.entity.ProcessedWebhookEvent;
import com.example.JEE.integration.stripe.StripeWebhookPayloadException;
import com.example.JEE.integration.stripe.StripeWebhookSignatureVerifier;
import java.time.Instant;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class StripeWebhookService {
    private static final Logger log = LoggerFactory.getLogger(StripeWebhookService.class);
    private static final Set<String> CHECKOUT_EVENTS = Set.of(
            "checkout.session.completed",
            "checkout.session.async_payment_succeeded",
            "checkout.session.async_payment_failed",
            "checkout.session.expired");

    private final PaymentDao paymentDao;
    private final ProcessedWebhookEventDao processedWebhookEventDao;
    private final StripeAccountStore stripeAccountStore;
    private final StripeWebhookSignatureVerifier signatureVerifier;
    private final ObjectMapper objectMapper;

    public StripeWebhookService(
            PaymentDao paymentDao,
            ProcessedWebhookEventDao processedWebhookEventDao,
            StripeAccountStore stripeAccountStore,
            StripeWebhookSignatureVerifier signatureVerifier,
            ObjectMapper objectMapper) {
        this.paymentDao = paymentDao;
        this.processedWebhookEventDao = processedWebhookEventDao;
        this.stripeAccountStore = stripeAccountStore;
        this.signatureVerifier = signatureVerifier;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void process(byte[] payload, String signatureHeader) {
        signatureVerifier.verify(payload, signatureHeader);
        JsonNode event;
        try {
            event = objectMapper.readTree(payload);
        } catch (JacksonException exception) {
            throw new StripeWebhookPayloadException("Stripe webhook payload is not valid JSON");
        }
        if (event == null || !event.isObject()) {
            throw new StripeWebhookPayloadException("Stripe webhook event must be a JSON object");
        }

        String eventId = requiredText(event.get("id"), "event id");
        String eventType = requiredText(event.get("type"), "event type");
        if (!CHECKOUT_EVENTS.contains(eventType)) {
            return;
        }
        String connectedAccountId = requiredText(event.get("account"), "connected account");
        if (processedWebhookEventDao.existsByStripeEventId(eventId)) {
            return;
        }

        JsonNode session = event.path("data").path("object");
        String sessionId = requiredText(session.get("id"), "Checkout Session id");
        Payment payment = paymentDao.findByStripeCheckoutSessionIdForUpdate(sessionId)
                .orElse(null);
        if (payment == null) {
            recordEvent(eventId, connectedAccountId, eventType);
            return;
        }

        String expectedAccountId = stripeAccountStore
                .findForTenant(payment.getTenant().getId())
                .stripeAccountId();
        if (!connectedAccountId.equals(expectedAccountId)) {
            log.warn("Ignoring Stripe event {} for an unexpected connected account", eventId);
            recordEvent(eventId, connectedAccountId, eventType);
            return;
        }

        Instant eventTime = eventTime(event);
        switch (eventType) {
            case "checkout.session.completed" -> {
                if ("paid".equals(session.path("payment_status").asText())) {
                    validateAmountAndCurrency(session, payment);
                    markSucceeded(payment, session, eventTime);
                }
            }
            case "checkout.session.async_payment_succeeded" -> {
                validateAmountAndCurrency(session, payment);
                markSucceeded(payment, session, eventTime);
            }
            case "checkout.session.async_payment_failed" -> markFailed(payment);
            case "checkout.session.expired" -> markExpired(payment);
            default -> {
                return;
            }
        }
        recordEvent(eventId, connectedAccountId, eventType);
    }

    private void markSucceeded(Payment payment, JsonNode session, Instant paidAt) {
        String paymentIntentId = objectId(session.get("payment_intent"));
        if (paymentIntentId != null) {
            payment.setStripePaymentIntentId(paymentIntentId);
        }
        if ("SUCCEEDED".equals(payment.getStatus())) {
            return;
        }

        payment.setStatus("SUCCEEDED");
        payment.setPaidAt(paidAt);
        Invoice invoice = payment.getInvoice();
        invoice.setStatus("PAID");
        invoice.setPaidAt(paidAt);
    }

    private void markFailed(Payment payment) {
        if ("PENDING".equals(payment.getStatus())) {
            payment.setStatus("FAILED");
            payment.setFailureReason("Stripe Checkout payment failed");
        }
    }

    private void markExpired(Payment payment) {
        if ("PENDING".equals(payment.getStatus())) {
            payment.setStatus("EXPIRED");
        }
    }

    private void validateAmountAndCurrency(JsonNode session, Payment payment) {
        JsonNode amount = session.get("amount_total");
        if (amount == null || !amount.isIntegralNumber()
                || amount.longValue() != payment.getAmountMinor()) {
            throw new StripeWebhookPayloadException(
                    "Stripe Checkout amount does not match the payment attempt");
        }
        String currency = requiredText(session.get("currency"), "Checkout currency");
        if (!currency.equalsIgnoreCase(payment.getCurrency().trim())) {
            throw new StripeWebhookPayloadException(
                    "Stripe Checkout currency does not match the payment attempt");
        }
    }

    private String objectId(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isTextual()) {
            return node.asText();
        }
        if (node.isObject() && node.path("id").isTextual()) {
            return node.path("id").asText();
        }
        return null;
    }

    private Instant eventTime(JsonNode event) {
        JsonNode created = event.get("created");
        return created != null && created.isIntegralNumber()
                ? Instant.ofEpochSecond(created.longValue())
                : Instant.now();
    }

    private String requiredText(JsonNode node, String field) {
        if (node == null || !node.isTextual() || node.asText().isBlank()) {
            throw new StripeWebhookPayloadException(
                    "Stripe webhook is missing " + field);
        }
        return node.asText();
    }

    private void recordEvent(String eventId, String accountId, String eventType) {
        ProcessedWebhookEvent processedEvent = new ProcessedWebhookEvent();
        processedEvent.setStripeEventId(eventId);
        processedEvent.setConnectedAccountId(accountId);
        processedEvent.setEventType(eventType);
        processedWebhookEventDao.save(processedEvent);
    }
}
