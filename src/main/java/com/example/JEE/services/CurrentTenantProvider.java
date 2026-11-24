package com.example.JEE.services;

import java.util.UUID;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentTenantProvider {
    public UUID requireCurrentTenantId() {
        return currentClaim("tenant_id", "No authenticated tenant is available");
    }

    public UUID requireCurrentUserId() {
        return currentClaim("user_id", "No authenticated user is available");
    }

    private UUID currentClaim(String claimName, String missingAuthenticationMessage) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
                || !authentication.isAuthenticated()) {
            throw new AuthenticationCredentialsNotFoundException(missingAuthenticationMessage);
        }

        String value = jwtAuthentication.getToken().getClaimAsString(claimName);
        if (value == null) {
            throw new AuthenticationCredentialsNotFoundException(
                    "Authenticated token is missing " + claimName);
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw new AuthenticationCredentialsNotFoundException(
                    "Authenticated token has an invalid " + claimName, exception);
        }
    }
}
