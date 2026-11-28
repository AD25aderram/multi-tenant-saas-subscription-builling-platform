package com.example.JEE.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.Properties;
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
    void sendsStyledHtmlAndPlainTextPaymentLinkWithEscapedDynamicValues() throws Exception {
        SmtpEmailSender emailSender = new SmtpEmailSender(
                mailSender,
                "smtp.example.com",
                "smtp-user",
                "smtp-password",
                true,
                "billing@example.com");
        when(mailSender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));

        emailSender.sendPaymentLink(
                "customer@example.com",
                "INV-2026-001 <test>",
                "https://checkout.stripe.test/session?ref=mail&source=invoice");

        ArgumentCaptor<MimeMessage> messageCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(messageCaptor.capture());
        MimeMessage message = messageCaptor.getValue();
        message.saveChanges();
        assertEquals("billing@example.com", ((InternetAddress) message.getFrom()[0]).getAddress());
        assertEquals(
                "customer@example.com",
                ((InternetAddress) message.getRecipients(Message.RecipientType.TO)[0]).getAddress());
        assertEquals("Your invoice INV-2026-001 <test> is ready", message.getSubject());
        assertTrue(message.getContentType().toLowerCase().contains("multipart"));

        String content = textContent(message);
        assertTrue(content.contains("Pay securely with Stripe"));
        assertTrue(content.contains("Your invoice is ready for payment."));
        assertTrue(content.contains("INV-2026-001 &lt;test&gt;"));
        assertTrue(content.contains(
                "href=\"https://checkout.stripe.test/session?ref=mail&amp;source=invoice\""));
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

    private String textContent(Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof Multipart multipart) {
            StringBuilder result = new StringBuilder();
            for (int index = 0; index < multipart.getCount(); index++) {
                result.append(textContent(multipart.getBodyPart(index)));
            }
            return result.toString();
        }
        return content instanceof String text ? text : "";
    }
}
