package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="plan_prices") @Getter @Setter
public class PlanPrice {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(name="tenant_id", nullable=false) private UUID tenantId;
    @Column(name="plan_id", nullable=false) private UUID planId;
    @Column(name="amount_minor", nullable=false) private long amountMinor;
    @Column(nullable=false, length=3) private String currency;
    @Column(name="effective_from", nullable=false) private Instant effectiveFrom;
    @Column(name="effective_until") private Instant effectiveUntil;
    @Column(name="created_at", nullable=false, insertable=false, updatable=false) private Instant createdAt;
}
