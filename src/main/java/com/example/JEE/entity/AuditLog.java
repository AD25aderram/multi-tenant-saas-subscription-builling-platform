package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity @Table(name="audit_logs") @Getter @Setter
public class AuditLog {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="tenant_id",nullable=false)
    private Tenant tenant;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id")
    private AppUser user;
    @Column(nullable=false,length=255) private String action;
    @Column(name="entity_type",nullable=false,length=255) private String entityType;
    @Column(name="entity_id") private UUID entityId;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name="before_state",columnDefinition="jsonb") private String beforeState;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name="after_state",columnDefinition="jsonb") private String afterState;
    @Column(name="created_at",nullable=false,insertable=false,updatable=false) private Instant createdAt;
}
