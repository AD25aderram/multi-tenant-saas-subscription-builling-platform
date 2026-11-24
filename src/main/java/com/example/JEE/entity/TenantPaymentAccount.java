package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="tenant_payment_accounts") @Getter @Setter
public class TenantPaymentAccount {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @OneToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false,unique=true)
    private Tenant tenant;
    @Column(name="stripe_account_id",nullable=false,unique=true,length=100) private String stripeAccountId;
    @Column(name="onboarding_status",nullable=false,length=30) private String onboardingStatus="NOT_STARTED";
    @Column(name="charges_enabled",nullable=false) private boolean chargesEnabled;
    @Column(name="payouts_enabled",nullable=false) private boolean payoutsEnabled;
    @Column(name="details_submitted",nullable=false) private boolean detailsSubmitted;
    @Column(name="requirements_status",length=30) private String requirementsStatus;
    @Column(name="created_at",nullable=false,insertable=false,updatable=false) private Instant createdAt;
    @Column(name="updated_at",nullable=false,insertable=false) private Instant updatedAt;

    @PreUpdate
    private void updateUpdatedAt() {
        updatedAt = Instant.now();
    }
}
