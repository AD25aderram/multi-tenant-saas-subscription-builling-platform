package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="payments") @Getter @Setter
public class Payment {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false)
    private Tenant tenant;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="invoice_id",nullable=false)
    private Invoice invoice;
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
    @Column(name="updated_at", nullable=false, insertable=false) private Instant updatedAt;

    @OneToMany(mappedBy="payment",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Notification> notifications = new LinkedHashSet<>();

    @PreUpdate
    private void updateUpdatedAt() {
        updatedAt = Instant.now();
    }
}
