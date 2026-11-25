package com.example.JEE.controller;

import com.example.JEE.dto.CreateTenantUserRequest;
import com.example.JEE.dto.CreateTenantUserResult;
import com.example.JEE.services.TenantUserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class TenantUserController {
    private final TenantUserService tenantUserService;

    public TenantUserController(TenantUserService tenantUserService) {
        this.tenantUserService = tenantUserService;
    }

    @PostMapping
    public ResponseEntity<CreateTenantUserResult> createUser(
            @RequestBody CreateTenantUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tenantUserService.createUser(request));
    }
}
