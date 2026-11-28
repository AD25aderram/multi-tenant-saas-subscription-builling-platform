package com.example.JEE.services;

import java.time.Duration;

public interface EmailSender {
    void sendPaymentLink(String recipientEmail, String invoiceNumber, String checkoutUrl);

    void sendPasswordReset(String recipientEmail, String resetUrl, Duration expiresIn);
}
