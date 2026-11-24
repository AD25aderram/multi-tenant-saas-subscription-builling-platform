package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="invoice_line_items") @Getter @Setter
public class InvoiceLineItem {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false)
    private Tenant tenant;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="invoice_id",nullable=false)
    private Invoice invoice;
    @Column(nullable=false, length=255) private String description;
    @Column(nullable=false) private long quantity;
    @Column(name="unit_amount_minor", nullable=false) private long unitAmountMinor;
    @Column(name="amount_minor", nullable=false) private long amountMinor;
    @Column(name="created_at", nullable=false, insertable=false, updatable=false) private Instant createdAt;
}
