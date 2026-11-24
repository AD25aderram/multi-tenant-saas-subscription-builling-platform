package com.example.JEE.dto;

public record UserSignInRequest(
    String tenantSlug,
    String email,
    String password
) {
    @Override
    public String toString() {
        return "UserSignInRequest[tenantSlug=" + tenantSlug
                + ", email=" + email
                + ", password=[REDACTED]]";
    }
}
