package com.example.JEE.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="processed_webhook_events") @Getter @Setter
public class ProcessedWebhookEvent {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(name="stripe_event_id", nullable=false, unique=true, length=100) private String stripeEventId;
    @Column(name="connected_account_id", nullable=false, length=100) private String connectedAccountId;
    @Column(name="event_type", nullable=false, length=100) private String eventType;
    @Column(name="processed_at", nullable=false, insertable=false, updatable=false) private Instant processedAt;
}
