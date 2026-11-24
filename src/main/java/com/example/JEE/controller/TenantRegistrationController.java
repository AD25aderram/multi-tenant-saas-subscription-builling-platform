package com.example.JEE.controller;

import com.example.JEE.dto.TenantSignUpRequest;
import com.example.JEE.dto.TenantSignUpResult;
import com.example.JEE.services.TenantSignUpService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tenants")
public class TenantRegistrationController {
    private final TenantSignUpService tenantSignUpService;

    public TenantRegistrationController(TenantSignUpService tenantSignUpService) {
        this.tenantSignUpService = tenantSignUpService;
    }

    @PostMapping("/register")
    public ResponseEntity<TenantSignUpResult> registerTenant(
            @RequestBody TenantSignUpRequest request) {
        TenantSignUpResult result = tenantSignUpService.signUp(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }
}
