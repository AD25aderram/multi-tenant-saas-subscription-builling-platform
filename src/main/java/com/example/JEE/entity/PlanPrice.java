package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="plan_prices") @Getter @Setter
public class PlanPrice {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false)
    private Tenant tenant;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="plan_id",nullable=false)
    private Plan plan;
    @Column(name="amount_minor", nullable=false) private long amountMinor;
    @Column(nullable=false, length=3) private String currency;
    @Column(name="effective_from", nullable=false) private Instant effectiveFrom;
    @Column(name="effective_until") private Instant effectiveUntil;
    @Column(name="created_at", nullable=false, insertable=false, updatable=false) private Instant createdAt;

    @OneToMany(mappedBy="planPrice",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<CustomerSubscription> subscriptions = new LinkedHashSet<>();
}
