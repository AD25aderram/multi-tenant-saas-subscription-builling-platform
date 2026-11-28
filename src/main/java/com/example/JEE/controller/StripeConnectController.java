package com.example.JEE.controller;

import com.example.JEE.dto.StripeOnboardingLinkResponse;
import com.example.JEE.dto.TenantPaymentAccountStatus;
import com.example.JEE.services.StripeConnectService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stripe/connect")
public class StripeConnectController {
    private final StripeConnectService stripeConnectService;

    public StripeConnectController(StripeConnectService stripeConnectService) {
        this.stripeConnectService = stripeConnectService;
    }

    @GetMapping("/status")
    public TenantPaymentAccountStatus getAccountStatus() {
        return stripeConnectService.getAccountStatus();
    }

    @PostMapping("/onboarding")
    public StripeOnboardingLinkResponse createOnboardingLink() {
        return new StripeOnboardingLinkResponse(
                stripeConnectService.createOnboardingLink());
    }

    @PostMapping("/synchronize")
    public TenantPaymentAccountStatus synchronizeAccountStatus() {
        return stripeConnectService.synchronizeAccountStatus();
    }
}
