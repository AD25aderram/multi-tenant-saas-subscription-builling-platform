package com.example.JEE.dto;

public record CustomerRequest(
        String firstName,
        String lastName,
        String email,
        String phone,
        String companyName) {}
