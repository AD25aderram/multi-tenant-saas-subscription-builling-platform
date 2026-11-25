package com.example.JEE.dto;

public record CreateTenantUserRequest(String email, String password, String role) {}
