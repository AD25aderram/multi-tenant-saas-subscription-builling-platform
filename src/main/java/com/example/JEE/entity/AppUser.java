package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="app_users",uniqueConstraints=@UniqueConstraint(columnNames={"tenant_id","email"})) @Getter @Setter
public class AppUser {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(name="tenant_id",nullable=false) private UUID tenantId;
    @Column(nullable=false,length=254) private String email;
    @Column(name="password_hash",nullable=false,length=255) private String passwordHash;
    @Column(nullable=false,length=20) private String status="ACTIVE";
    @Column(name="created_at",nullable=false,insertable=false,updatable=false) private Instant createdAt;
    @Column(name="updated_at",nullable=false,insertable=false,updatable=false) private Instant updatedAt;
}
