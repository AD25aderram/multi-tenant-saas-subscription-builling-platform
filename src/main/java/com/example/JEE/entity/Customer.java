package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "customers", uniqueConstraints = @UniqueConstraint(columnNames = {"tenant_id", "email"}))
@Getter @Setter
public class Customer {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false)
    private Tenant tenant;
    @Column(name="first_name", nullable=false, length=100) private String firstName;
    @Column(name="last_name", nullable=false, length=100) private String lastName;
    @Column(nullable=false, length=254) private String email;
    @Column(length=30) private String phone;
    @Column(name="company_name", length=150) private String companyName;
    @Column(nullable=false, length=20) private String status = "ACTIVE";
    @Column(name="created_at", nullable=false, insertable=false, updatable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false, insertable=false) private Instant updatedAt;

    @OneToMany(mappedBy="customer",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<CustomerSubscription> subscriptions = new LinkedHashSet<>();
    @OneToMany(mappedBy="customer",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Invoice> invoices = new LinkedHashSet<>();
    @OneToMany(mappedBy="customer",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<Notification> notifications = new LinkedHashSet<>();

    @PreUpdate
    private void updateUpdatedAt() {
        updatedAt = Instant.now();
    }
}
