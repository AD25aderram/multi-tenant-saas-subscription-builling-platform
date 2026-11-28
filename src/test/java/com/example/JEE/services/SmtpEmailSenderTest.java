package com.example.JEE.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(MockitoExtension.class)
class SmtpEmailSenderTest {
    @Mock
    private JavaMailSender mailSender;

    @Test
    void sendsInvoiceNumberAndCheckoutUrlToCustomer() {
        SmtpEmailSender emailSender = new SmtpEmailSender(
                mailSender,
                "smtp.example.com",
                "smtp-user",
                "smtp-password",
                true,
                "billing@example.com");

        emailSender.sendPaymentLink(
                "customer@example.com",
                "INV-2026-001",
                "https://checkout.stripe.test/session");

        ArgumentCaptor<SimpleMailMessage> messageCaptor =
                ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(messageCaptor.capture());
        SimpleMailMessage message = messageCaptor.getValue();
        assertEquals("billing@example.com", message.getFrom());
        assertEquals("customer@example.com", message.getTo()[0]);
        assertEquals("Payment link for invoice INV-2026-001", message.getSubject());
        assertTrue(message.getText().contains("INV-2026-001"));
        assertTrue(message.getText().contains("https://checkout.stripe.test/session"));
    }

    @Test
    void sendsPasswordResetLinkAndExpiryToUser() {
        SmtpEmailSender emailSender = new SmtpEmailSender(
                mailSender,
                "smtp.example.com",
                "smtp-user",
                "smtp-password",
                true,
                "billing@example.com");

        emailSender.sendPasswordReset(
                "user@example.com",
                "https://app.example.com/#password-reset?token=single-use-token",
                Duration.ofMinutes(30));

        ArgumentCaptor<SimpleMailMessage> messageCaptor =
                ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(messageCaptor.capture());
        SimpleMailMessage message = messageCaptor.getValue();
        assertEquals("billing@example.com", message.getFrom());
        assertEquals("user@example.com", message.getTo()[0]);
        assertEquals("Reset your Billflow password", message.getSubject());
        assertTrue(message.getText().contains(
                "https://app.example.com/#password-reset?token=single-use-token"));
        assertTrue(message.getText().contains("expires in 30 minutes"));
    }
}
