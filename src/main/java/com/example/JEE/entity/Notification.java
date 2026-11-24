package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="notifications") @Getter @Setter
public class Notification {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false)
    private Tenant tenant;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="customer_id",nullable=false)
    private Customer customer;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="invoice_id")
    private Invoice invoice;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="payment_id")
    private Payment payment;
    @Column(nullable=false,length=30) private String type;
    @Column(name="recipient_email",nullable=false,length=254) private String recipientEmail;
    @Column(nullable=false,length=20) private String status="PENDING";
    @Column(name="retry_count",nullable=false) private int retryCount;
    @Column(name="sent_at") private Instant sentAt;
    @Column(name="created_at",nullable=false,insertable=false,updatable=false) private Instant createdAt;
}
