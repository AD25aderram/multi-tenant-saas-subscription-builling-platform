package com.example.JEE.controller;

import com.example.JEE.dto.AddPlanPriceRequest;
import com.example.JEE.dto.PlanPriceResponse;
import com.example.JEE.dto.PlanRequest;
import com.example.JEE.dto.PlanResponse;
import com.example.JEE.services.PlanService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/plans")
public class PlanController {
    private final PlanService planService;

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    @GetMapping
    public List<PlanResponse> listPlans() {
        return planService.listPlans();
    }

    @PostMapping
    public ResponseEntity<PlanResponse> createPlan(@RequestBody PlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(planService.createPlan(request));
    }

    @PutMapping("/{planId}")
    public PlanResponse updatePlan(
            @PathVariable UUID planId,
            @RequestBody PlanRequest request) {
        return planService.updatePlan(planId, request);
    }

    @PatchMapping("/{planId}/deactivate")
    public PlanResponse deactivatePlan(@PathVariable UUID planId) {
        return planService.deactivatePlan(planId);
    }

    @PostMapping("/{planId}/prices")
    public ResponseEntity<PlanPriceResponse> addPrice(
            @PathVariable UUID planId,
            @RequestBody AddPlanPriceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(planService.addPrice(planId, request));
    }

    @GetMapping("/{planId}/prices/{priceId}/validate")
    public PlanPriceResponse validatePrice(
            @PathVariable UUID planId,
            @PathVariable UUID priceId,
            @RequestParam Instant at) {
        return planService.validatePrice(planId, priceId, at);
    }
}
