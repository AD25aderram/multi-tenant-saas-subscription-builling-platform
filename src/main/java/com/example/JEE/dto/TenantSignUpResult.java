package com.example.JEE.dto;

import java.util.UUID;

public record TenantSignUpResult(UUID tenantId, UUID adminUserId) {

}
