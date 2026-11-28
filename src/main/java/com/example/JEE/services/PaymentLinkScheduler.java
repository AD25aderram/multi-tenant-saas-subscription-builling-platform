package com.example.JEE.services;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentLinkScheduler {
    private final PaymentLinkAutomationService automationService;

    public PaymentLinkScheduler(PaymentLinkAutomationService automationService) {
        this.automationService = automationService;
    }

    @Scheduled(cron = "0 * * * * *", zone = "UTC")
    public void createPaymentLinksForOpenInvoices() {
        automationService.processOpenInvoices();
    }
}
