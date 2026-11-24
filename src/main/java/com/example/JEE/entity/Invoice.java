package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="invoices") @Getter @Setter
public class Invoice {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false)
    private Tenant tenant;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="customer_id",nullable=false)
    private Customer customer;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="subscription_id",nullable=false)
    private CustomerSubscription subscription;
    @Column(name="invoice_number", nullable=false, length=50) private String invoiceNumber;
    @Column(nullable=false, length=20) private String status = "DRAFT";
    @Column(name="period_start", nullable=false) private Instant periodStart;
    @Column(name="period_end", nullable=false) private Instant periodEnd;
    @Column(name="subtotal_minor", nullable=false) private long subtotalMinor;
    @Column(name="tax_minor", nullable=false) private long taxMinor;
    @Column(name="total_minor", nullable=false) private long totalMinor;
    @Column(nullable=false, length=3) private String currency;
    @Column(name="due_date", nullable=false) private Instant dueDate;
    @Column(name="paid_at") private Instant paidAt;
    @Version @Column(nullable=false) private long version;
    @Column(name="created_at", nullable=false, insertable=false, updatable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false, insertable=false) private Instant updatedAt;

    @OneToMany(mappedBy="invoice",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<InvoiceLineItem> lineItems = new LinkedHashSet<>();
    @OneToMany(mappedBy="invoice",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Payment> payments = new LinkedHashSet<>();
    @OneToMany(mappedBy="invoice",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Notification> notifications = new LinkedHashSet<>();

    @PreUpdate
    private void updateUpdatedAt() {
        updatedAt = Instant.now();
    }
}
