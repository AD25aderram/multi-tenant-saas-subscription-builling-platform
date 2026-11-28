package com.example.JEE.services;

public interface EmailSender {
    void sendPaymentLink(String recipientEmail, String invoiceNumber, String checkoutUrl);
}
