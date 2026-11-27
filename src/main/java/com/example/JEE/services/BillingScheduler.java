package com.example.JEE.services;

import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class BillingScheduler {
    private final BillingService billingService;

    public BillingScheduler(BillingService billingService) {
        this.billingService = billingService;
    }

    @Scheduled(cron = "0 * * * * *", zone = "UTC")
    public void runHourlyBilling() {
        billingService.processHourlyBilling(Instant.now());
    }
}
