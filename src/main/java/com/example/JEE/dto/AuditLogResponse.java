package com.example.JEE.dto;

import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(
        UUID id,
        Instant createdAt,
        String actorEmail,
        String action,
        String entityType,
        UUID entityId,
        String beforeState,
        String afterState) {}
