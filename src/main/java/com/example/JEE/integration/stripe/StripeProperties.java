package com.example.JEE.integration.stripe;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class StripeProperties {
    private final String secretKey;
    private final String apiBaseUrl;
    private final String onboardingReturnUrl;
    private final String onboardingRefreshUrl;
    private final String checkoutSuccessUrl;
    private final String checkoutCancelUrl;
    private final String apiVersion;

    public StripeProperties(
            @Value("${app.stripe.secret-key:}") String secretKey,
            @Value("${app.stripe.api-base-url:https://api.stripe.com}") String apiBaseUrl,
            @Value("${app.stripe.onboarding-return-url}") String onboardingReturnUrl,
            @Value("${app.stripe.onboarding-refresh-url}") String onboardingRefreshUrl,
            @Value("${app.stripe.checkout-success-url}") String checkoutSuccessUrl,
            @Value("${app.stripe.checkout-cancel-url}") String checkoutCancelUrl,
            @Value("${app.stripe.api-version:2026-11-18.endive}") String apiVersion) {
        this.secretKey = secretKey;
        this.apiBaseUrl = apiBaseUrl;
        this.onboardingReturnUrl = onboardingReturnUrl;
        this.onboardingRefreshUrl = onboardingRefreshUrl;
        this.checkoutSuccessUrl = checkoutSuccessUrl;
        this.checkoutCancelUrl = checkoutCancelUrl;
        this.apiVersion = apiVersion;
    }

    public String secretKey() {
        return secretKey;
    }

    public String apiBaseUrl() {
        return apiBaseUrl;
    }

    public String onboardingReturnUrl() {
        return onboardingReturnUrl;
    }

    public String onboardingRefreshUrl() {
        return onboardingRefreshUrl;
    }

    public String checkoutSuccessUrl() {
        return checkoutSuccessUrl;
    }

    public String checkoutCancelUrl() {
        return checkoutCancelUrl;
    }

    public String apiVersion() {
        return apiVersion;
    }
}
