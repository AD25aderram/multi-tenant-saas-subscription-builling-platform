package com.example.JEE.dto;

public record PasswordResetRequest(String tenantSlug, String email) {}
