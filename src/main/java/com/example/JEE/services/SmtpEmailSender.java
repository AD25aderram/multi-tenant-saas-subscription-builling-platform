package com.example.JEE.services;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.email", name = "enabled", havingValue = "true")
public class SmtpEmailSender implements EmailSender {
    private final JavaMailSender mailSender;
    private final String fromAddress;

    public SmtpEmailSender(
            JavaMailSender mailSender,
            @Value("${spring.mail.host:}") String host,
            @Value("${spring.mail.username:}") String username,
            @Value("${spring.mail.password:}") String password,
            @Value("${spring.mail.properties.mail.smtp.auth:true}") boolean smtpAuth,
            @Value("${app.email.from:}") String fromAddress) {
        if (host == null || host.isBlank()) {
            throw new IllegalStateException("Set MAIL_HOST when EMAIL_ENABLED is true");
        }
        if (fromAddress == null || fromAddress.isBlank()) {
            throw new IllegalStateException("Set MAIL_FROM when EMAIL_ENABLED is true");
        }
        if (smtpAuth && ((username == null || username.isBlank())
                || (password == null || password.isBlank()))) {
            throw new IllegalStateException(
                    "Set MAIL_USERNAME and MAIL_PASSWORD when SMTP authentication is enabled");
        }
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    @Override
    public void sendPaymentLink(String recipientEmail, String invoiceNumber, String checkoutUrl) {
        if (recipientEmail == null || recipientEmail.isBlank()
                || invoiceNumber == null || invoiceNumber.isBlank()
                || checkoutUrl == null || checkoutUrl.isBlank()) {
            throw new IllegalArgumentException(
                    "Recipient, invoice number, and Checkout URL are required");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(recipientEmail);
        message.setSubject("Payment link for invoice " + invoiceNumber);
        message.setText("""
                Your invoice %s is ready for payment.

                Complete your payment securely using this Stripe Checkout link:
                %s

                If you have questions about this invoice, please contact the business that issued it.
                """.formatted(invoiceNumber, checkoutUrl));
        mailSender.send(message);
    }

    @Override
    public void sendPasswordReset(String recipientEmail, String resetUrl, Duration expiresIn) {
        if (recipientEmail == null || recipientEmail.isBlank()
                || resetUrl == null || resetUrl.isBlank()
                || expiresIn == null || expiresIn.isZero() || expiresIn.isNegative()) {
            throw new IllegalArgumentException(
                    "Recipient, reset URL, and a positive expiry are required");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(recipientEmail);
        message.setSubject("Reset your Billflow password");
        message.setText("""
                We received a request to reset your Billflow password.

                Use this link to choose a new password:
                %s

                This link expires in %d minutes and can only be used once. If you did not request
                a password reset, you can ignore this email.
                """.formatted(resetUrl, expiresIn.toMinutes()));
        mailSender.send(message);
    }
}
