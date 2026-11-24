package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="plans") @Getter @Setter
public class Plan {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false)
    private Tenant tenant;
    @Column(nullable=false, length=100) private String name;
    @Column(columnDefinition="text") private String description;
    @Column(name="billing_interval", nullable=false, length=20) private String billingInterval;
    @Column(name="interval_count", nullable=false) private int intervalCount;
    @Column(nullable=false) private boolean active = true;
    @Column(name="created_at", nullable=false, insertable=false, updatable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false, insertable=false) private Instant updatedAt;

    @OneToMany(mappedBy="plan",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<PlanPrice> prices = new LinkedHashSet<>();
    @OneToMany(mappedBy="plan",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<CustomerSubscription> subscriptions = new LinkedHashSet<>();

    @PreUpdate
    private void updateUpdatedAt() {
        updatedAt = Instant.now();
    }
}
