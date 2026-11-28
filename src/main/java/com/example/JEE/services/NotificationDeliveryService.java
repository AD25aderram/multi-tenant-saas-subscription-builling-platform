package com.example.JEE.services;

import com.example.JEE.dao.NotificationDao;
import com.example.JEE.entity.Invoice;
import com.example.JEE.entity.Notification;
import com.example.JEE.entity.Payment;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(prefix = "app.email", name = "enabled", havingValue = "true")
public class NotificationDeliveryService {
    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryService.class);
    private static final String PAYMENT_LINK = "PAYMENT_LINK";

    private final NotificationDao notificationDao;
    private final EmailSender emailSender;
    private final int maxAttempts;

    public NotificationDeliveryService(
            NotificationDao notificationDao,
            EmailSender emailSender,
            @Value("${app.email.max-attempts:3}") int maxAttempts) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("Email retry limit must be at least one");
        }
        this.notificationDao = notificationDao;
        this.emailSender = emailSender;
        this.maxAttempts = maxAttempts;
    }

    @Transactional
    public void deliver(UUID notificationId) {
        Notification notification = notificationDao.findByIdForUpdate(notificationId)
                .orElse(null);
        if (notification == null
                || !PAYMENT_LINK.equals(notification.getType())
                || !"PENDING".equals(notification.getStatus())) {
            return;
        }

        Payment payment = notification.getPayment();
        Invoice invoice = notification.getInvoice();
        if (payment == null
                || invoice == null
                || payment.getCheckoutUrl() == null
                || payment.getCheckoutUrl().isBlank()) {
            notification.setRetryCount(notification.getRetryCount() + 1);
            notification.setStatus("FAILED");
            notificationDao.save(notification);
            log.error("Marking malformed payment-link notification {} as failed", notificationId);
            return;
        }

        try {
            emailSender.sendPaymentLink(
                    notification.getRecipientEmail(),
                    invoice.getInvoiceNumber(),
                    payment.getCheckoutUrl());
            notification.setStatus("SENT");
            notification.setSentAt(Instant.now());
        } catch (MailException exception) {
            int retryCount = notification.getRetryCount() + 1;
            notification.setRetryCount(retryCount);
            notification.setStatus(retryCount >= maxAttempts ? "FAILED" : "PENDING");
            notificationDao.save(notification);
            if ("FAILED".equals(notification.getStatus())) {
                log.error(
                        "Payment-link email failed permanently for notification {} after {} attempts",
                        notificationId,
                        retryCount,
                        exception);
            } else {
                log.warn(
                        "Payment-link email failed for notification {} on attempt {}",
                        notificationId,
                        retryCount,
                        exception);
            }
            return;
        }
        notificationDao.save(notification);
    }
}
