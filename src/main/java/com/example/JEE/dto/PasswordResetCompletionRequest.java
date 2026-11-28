package com.example.JEE.dto;

public record PasswordResetCompletionRequest(String token, String newPassword) {}
