package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="customer_subscriptions") @Getter @Setter
public class CustomerSubscription {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(name="tenant_id", nullable=false) private UUID tenantId;
    @Column(name="customer_id", nullable=false) private UUID customerId;
    @Column(name="plan_id", nullable=false) private UUID planId;
    @Column(name="plan_price_id", nullable=false) private UUID planPriceId;
    @Column(nullable=false, length=20) private String status = "PENDING";
    @Column(name="start_date", nullable=false) private Instant startDate;
    @Column(name="current_period_start", nullable=false) private Instant currentPeriodStart;
    @Column(name="current_period_end", nullable=false) private Instant currentPeriodEnd;
    @Column(name="next_billing_date", nullable=false) private Instant nextBillingDate;
    @Column(name="cancel_at_period_end", nullable=false) private boolean cancelAtPeriodEnd;
    @Version @Column(nullable=false) private long version;
    @Column(name="created_at", nullable=false, insertable=false, updatable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false, insertable=false, updatable=false) private Instant updatedAt;
}
