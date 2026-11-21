package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="payments") @Getter @Setter
public class Payment {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(name="tenant_id", nullable=false) private UUID tenantId;
    @Column(name="invoice_id", nullable=false) private UUID invoiceId;
    @Column(name="attempt_number", nullable=false) private int attemptNumber;
    @Column(name="amount_minor", nullable=false) private long amountMinor;
    @Column(nullable=false, length=3) private String currency;
    @Column(nullable=false, length=20) private String status = "PENDING";
    @Column(name="stripe_checkout_session_id", nullable=false, unique=true, length=100) private String stripeCheckoutSessionId;
    @Column(name="stripe_payment_intent_id", unique=true, length=100) private String stripePaymentIntentId;
    @Column(name="checkout_url", columnDefinition="text") private String checkoutUrl;
    @Column(name="expires_at", nullable=false) private Instant expiresAt;
    @Column(name="paid_at") private Instant paidAt;
    @Column(name="failure_reason", length=255) private String failureReason;
    @Column(name="idempotency_key", nullable=false, unique=true, length=100) private String idempotencyKey;
    @Column(name="created_at", nullable=false, insertable=false, updatable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false, insertable=false, updatable=false) private Instant updatedAt;
}
