package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="invoices") @Getter @Setter
public class Invoice {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(name="tenant_id", nullable=false) private UUID tenantId;
    @Column(name="customer_id", nullable=false) private UUID customerId;
    @Column(name="subscription_id", nullable=false) private UUID subscriptionId;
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
    @Column(name="updated_at", nullable=false, insertable=false, updatable=false) private Instant updatedAt;
}
