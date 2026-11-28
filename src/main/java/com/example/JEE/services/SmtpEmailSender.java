package com.example.JEE.services;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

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

        String subject = "Your invoice " + invoiceNumber + " is ready";
        String plainText = """
                Your invoice %s is ready for payment.

                Pay securely using this Stripe Checkout link:
                %s

                If you have questions about this invoice, please contact the business that issued it.
                """.formatted(invoiceNumber, checkoutUrl);

        String escapedInvoiceNumber = HtmlUtils.htmlEscape(invoiceNumber);
        String escapedCheckoutUrl = HtmlUtils.htmlEscape(checkoutUrl);
        String htmlText = """
                <!doctype html>
                <html lang="en">
                <body style="margin:0;padding:24px;background-color:#f3f4f6;color:#17233c;font-family:Arial,Helvetica,sans-serif;">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background-color:#f3f4f6;">
                    <tr><td align="center" style="padding:24px 12px;">
                      <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:600px;background-color:#ffffff;border-radius:12px;">
                        <tr><td style="padding:32px;background-color:#1d4ed8;color:#ffffff;">
                          <p style="margin:0 0 8px;font-size:12px;font-weight:bold;letter-spacing:1px;">BILLFLOW</p>
                          <h1 style="margin:0;font-size:26px;line-height:1.3;">Your invoice is ready</h1>
                        </td></tr>
                        <tr><td style="padding:32px;">
                          <p style="margin:0 0 20px;font-size:16px;line-height:1.6;">Your invoice is ready for payment.</p>
                          <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="margin-bottom:24px;background-color:#f8fafc;border:1px solid #e2e8f0;border-radius:8px;">
                            <tr><td style="padding:16px 20px;">
                              <p style="margin:0 0 4px;color:#64748b;font-size:12px;text-transform:uppercase;letter-spacing:.5px;">Invoice</p>
                              <p style="margin:0;color:#17233c;font-size:18px;font-weight:bold;">%s</p>
                            </td></tr>
                          </table>
                          <table role="presentation" cellpadding="0" cellspacing="0">
                            <tr><td align="center" style="border-radius:8px;background-color:#2563eb;">
                              <a href="%s" style="display:inline-block;padding:14px 22px;border:1px solid #2563eb;border-radius:8px;color:#ffffff;font-size:16px;font-weight:bold;text-decoration:none;">Pay securely with Stripe</a>
                            </td></tr>
                          </table>
                          <p style="margin:20px 0 8px;color:#475569;font-size:14px;line-height:1.6;">You will complete payment on Stripe's secure checkout page.</p>
                          <p style="margin:0;color:#64748b;font-size:13px;line-height:1.6;">If the button does not work, copy and paste this link into your browser:</p>
                          <p style="margin:8px 0 0;word-break:break-all;font-size:13px;line-height:1.6;"><a href="%s" style="color:#2563eb;">%s</a></p>
                          <hr style="margin:28px 0;border:0;border-top:1px solid #e2e8f0;">
                          <p style="margin:0;color:#64748b;font-size:13px;line-height:1.6;">Questions about this invoice? Please contact the business that issued it.</p>
                        </td></tr>
                      </table>
                      <p style="margin:16px 0 0;color:#94a3b8;font-size:12px;">Sent by Billflow</p>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(
                escapedInvoiceNumber,
                escapedCheckoutUrl,
                escapedCheckoutUrl,
                escapedCheckoutUrl);

        MimeMessage message = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(
                    message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(fromAddress);
            helper.setTo(recipientEmail);
            helper.setSubject(subject);
            helper.setText(plainText, htmlText);
        } catch (MessagingException exception) {
            throw new IllegalStateException("Unable to create payment-link email", exception);
        }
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
