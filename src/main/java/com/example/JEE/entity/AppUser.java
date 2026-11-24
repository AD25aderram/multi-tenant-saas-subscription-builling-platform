package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="app_users",uniqueConstraints=@UniqueConstraint(columnNames={"tenant_id","email"})) @Getter @Setter
public class AppUser {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false)
    private Tenant tenant;
    @Column(nullable=false,length=254) private String email;
    @Column(name="password_hash",nullable=false,length=255) private String passwordHash;
    @Column(nullable=false,length=20) private String status="ACTIVE";
    @Column(name="created_at",nullable=false,insertable=false,updatable=false) private Instant createdAt;
    @Column(name="updated_at",nullable=false,insertable=false) private Instant updatedAt;

    @OneToMany(mappedBy="user",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<UserRole> userRoles = new LinkedHashSet<>();
    @OneToMany(mappedBy="user",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<RefreshToken> refreshTokens = new LinkedHashSet<>();
    @OneToMany(mappedBy="user",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<PasswordResetToken> passwordResetTokens = new LinkedHashSet<>();
    @OneToMany(mappedBy="user",fetch=FetchType.LAZY) @Setter(AccessLevel.NONE)
    private Set<AuditLog> auditLogs = new LinkedHashSet<>();

    @Transient
    public Set<Role> getRoles() {
        return userRoles.stream().map(UserRole::getRole).collect(Collectors.toUnmodifiableSet());
    }

    @PreUpdate
    private void updateUpdatedAt() {
        updatedAt = Instant.now();
    }
}
