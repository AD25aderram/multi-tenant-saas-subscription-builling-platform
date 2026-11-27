package com.example.JEE.controller;

import com.example.JEE.dto.InvoiceResponse;
import com.example.JEE.services.BillingService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {
    private final BillingService billingService;

    public InvoiceController(BillingService billingService) {
        this.billingService = billingService;
    }

    @GetMapping
    public List<InvoiceResponse> listInvoices() {
        return billingService.listInvoices();
    }
}
