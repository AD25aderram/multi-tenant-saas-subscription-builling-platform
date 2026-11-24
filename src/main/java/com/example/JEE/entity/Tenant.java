package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="tenants") @Getter @Setter
public class Tenant {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(nullable=false,length=150) private String name;
    @Column(nullable=false,unique=true,length=63) private String slug;
    @Column(nullable=false,length=254) private String email;
    @Column(nullable=false,length=2) private String country;
    @Column(nullable=false,length=3) private String currency;
    @Column(nullable=false,length=50) private String timezone;
    @Column(nullable=false,length=20) private String status="ACTIVE";
    @Column(name="created_at",nullable=false,insertable=false,updatable=false) private Instant createdAt;
    @Column(name="updated_at",nullable=false,insertable=false) private Instant updatedAt;

    @OneToMany(mappedBy="tenant", fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<AppUser> users = new LinkedHashSet<>();
    @OneToOne(mappedBy="tenant", fetch=FetchType.LAZY)
    private TenantPaymentAccount paymentAccount;
    @OneToMany(mappedBy="tenant", fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Customer> customers = new LinkedHashSet<>();
    @OneToMany(mappedBy="tenant", fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Plan> plans = new LinkedHashSet<>();
    @OneToMany(mappedBy="tenant", fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<PlanPrice> planPrices = new LinkedHashSet<>();
    @OneToMany(mappedBy="tenant", fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<CustomerSubscription> subscriptions = new LinkedHashSet<>();
    @OneToMany(mappedBy="tenant", fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Invoice> invoices = new LinkedHashSet<>();
    @OneToMany(mappedBy="tenant", fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<InvoiceLineItem> invoiceLineItems = new LinkedHashSet<>();
    @OneToMany(mappedBy="tenant", fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Payment> payments = new LinkedHashSet<>();
    @OneToMany(mappedBy="tenant", fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Notification> notifications = new LinkedHashSet<>();
    @OneToMany(mappedBy="tenant", fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<AuditLog> auditLogs = new LinkedHashSet<>();

    @PreUpdate
    private void updateUpdatedAt() {
        updatedAt = Instant.now();
    }
}
