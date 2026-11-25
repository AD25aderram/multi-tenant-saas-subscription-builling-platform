package com.example.JEE.dto;

import java.util.UUID;

public record CreateTenantUserResult(UUID userId, String email, String role) {}
