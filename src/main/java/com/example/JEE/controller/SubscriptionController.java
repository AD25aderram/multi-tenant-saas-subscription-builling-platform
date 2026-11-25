package com.example.JEE.controller;

import com.example.JEE.dto.CancelAtPeriodEndRequest;
import com.example.JEE.dto.ChangeSubscriptionPriceRequest;
import com.example.JEE.dto.CreateSubscriptionRequest;
import com.example.JEE.dto.SubscriptionResponse;
import com.example.JEE.services.SubscriptionService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/subscriptions")
public class SubscriptionController {
    private final SubscriptionService subscriptionService;

    public SubscriptionController(SubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @GetMapping
    public List<SubscriptionResponse> listSubscriptions() {
        return subscriptionService.listSubscriptions();
    }

    @GetMapping("/{subscriptionId}")
    public SubscriptionResponse getSubscription(@PathVariable UUID subscriptionId) {
        return subscriptionService.getSubscription(subscriptionId);
    }

    @PostMapping
    public ResponseEntity<SubscriptionResponse> subscribe(
            @RequestBody CreateSubscriptionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(subscriptionService.subscribe(request));
    }

    @PatchMapping("/{subscriptionId}/price")
    public SubscriptionResponse schedulePriceChange(
            @PathVariable UUID subscriptionId,
            @RequestBody ChangeSubscriptionPriceRequest request) {
        return subscriptionService.schedulePriceChange(subscriptionId, request);
    }

    @PatchMapping("/{subscriptionId}/cancel-at-period-end")
    public SubscriptionResponse setCancelAtPeriodEnd(
            @PathVariable UUID subscriptionId,
            @RequestBody CancelAtPeriodEndRequest request) {
        return subscriptionService.setCancelAtPeriodEnd(subscriptionId, request);
    }

    @PostMapping("/{subscriptionId}/cancel")
    public SubscriptionResponse cancelImmediately(@PathVariable UUID subscriptionId) {
        return subscriptionService.cancelImmediately(subscriptionId);
    }

}
