package com.example.JEE.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PaymentReturnController {
    @GetMapping("/payment/success")
    public String paymentSuccess() {
        return "redirect:/payment-success.html";
    }

    @GetMapping("/payment/cancelled")
    public String paymentCancelled() {
        return "redirect:/payment-cancelled.html";
    }
}
