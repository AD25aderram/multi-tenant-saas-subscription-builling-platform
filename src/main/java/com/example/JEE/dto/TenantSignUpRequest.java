package com.example.JEE.dto;

public record TenantSignUpRequest(
        String tenantName,
        String tenantSlug,
        String tenantEmail,
        String country,
        String currency,
        String timezone,
        String adminEmail,
        String password) {

    @Override
    public String toString() {
        return "TenantSignUpRequest[tenantName=" + tenantName
                + ", tenantSlug=" + tenantSlug
                + ", tenantEmail=" + tenantEmail
                + ", country=" + country
                + ", currency=" + currency
                + ", timezone=" + timezone
                + ", adminEmail=" + adminEmail
                + ", password=[REDACTED]]";
    }
}