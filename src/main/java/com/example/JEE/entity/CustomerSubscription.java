package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="customer_subscriptions") @Getter @Setter
public class CustomerSubscription {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false)
    private Tenant tenant;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="customer_id",nullable=false)
    private Customer customer;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="plan_id",nullable=false)
    private Plan plan;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="plan_price_id",nullable=false)
    private PlanPrice planPrice;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="scheduled_plan_price_id")
    private PlanPrice scheduledPlanPrice;
    @Column(nullable=false, length=20) private String status = "PENDING";
    @Column(name="billing_interval", nullable=false, length=20) private String billingInterval;
    @Column(name="interval_count", nullable=false) private int intervalCount;
    @Column(name="billing_anchor_day", nullable=false) private int billingAnchorDay;
    @Column(name="start_date", nullable=false) private Instant startDate;
    @Column(name="current_period_start", nullable=false) private Instant currentPeriodStart;
    @Column(name="current_period_end", nullable=false) private Instant currentPeriodEnd;
    @Column(name="next_billing_date", nullable=false) private Instant nextBillingDate;
    @Column(name="cancel_at_period_end", nullable=false) private boolean cancelAtPeriodEnd;
    @Version @Column(nullable=false) private long version;
    @Column(name="created_at", nullable=false, insertable=false, updatable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false, insertable=false) private Instant updatedAt;

    @OneToMany(mappedBy="subscription",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Invoice> invoices = new LinkedHashSet<>();

    @PreUpdate
    private void updateUpdatedAt() {
        updatedAt = Instant.now();
    }
}
