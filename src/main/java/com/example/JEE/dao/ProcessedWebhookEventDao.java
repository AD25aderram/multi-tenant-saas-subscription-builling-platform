package com.example.JEE.dao;

import com.example.JEE.entity.ProcessedWebhookEvent;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedWebhookEventDao extends JpaRepository<ProcessedWebhookEvent, UUID> {
    boolean existsByStripeEventId(String stripeEventId);
}
