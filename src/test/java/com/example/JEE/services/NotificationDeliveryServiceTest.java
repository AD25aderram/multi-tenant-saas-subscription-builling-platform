package com.example.JEE.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.JEE.dao.NotificationDao;
import com.example.JEE.entity.Customer;
import com.example.JEE.entity.Invoice;
import com.example.JEE.entity.Notification;
import com.example.JEE.entity.Payment;
import com.example.JEE.entity.Tenant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;

@ExtendWith(MockitoExtension.class)
class NotificationDeliveryServiceTest {
    @Mock
    private NotificationDao notificationDao;

    @Mock
    private EmailSender emailSender;

    private final UUID notificationId = UUID.randomUUID();
    private Notification notification;
    private NotificationDeliveryService deliveryService;

    @BeforeEach
    void setUp() {
        deliveryService = new NotificationDeliveryService(notificationDao, emailSender, 3);
        notification = paymentLinkNotification();
        when(notificationDao.findByIdForUpdate(notificationId))
                .thenReturn(Optional.of(notification));
    }

    @Test
    void marksNotificationSentAfterSuccessfulDelivery() {
        deliveryService.deliver(notificationId);

        assertEquals("SENT", notification.getStatus());
        assertNotNull(notification.getSentAt());
        verify(emailSender).sendPaymentLink(
                "customer@example.com",
                "INV-2026-001",
                "https://checkout.stripe.test/session");
        verify(notificationDao).save(notification);
    }

    @Test
    void retriesFailuresAndMarksNotificationFailedAtAttemptLimit() {
        doThrow(new MailSendException("SMTP unavailable"))
                .when(emailSender)
                .sendPaymentLink(
                        "customer@example.com",
                        "INV-2026-001",
                        "https://checkout.stripe.test/session");

        deliveryService.deliver(notificationId);
        assertEquals("PENDING", notification.getStatus());
        assertEquals(1, notification.getRetryCount());

        deliveryService.deliver(notificationId);
        assertEquals("PENDING", notification.getStatus());
        assertEquals(2, notification.getRetryCount());

        deliveryService.deliver(notificationId);
        assertEquals("FAILED", notification.getStatus());
        assertEquals(3, notification.getRetryCount());
        verify(emailSender, times(3)).sendPaymentLink(
                "customer@example.com",
                "INV-2026-001",
                "https://checkout.stripe.test/session");
        verify(notificationDao, times(3)).save(notification);
    }

    private Notification paymentLinkNotification() {
        Tenant tenant = new Tenant();
        Customer customer = new Customer();
        customer.setTenant(tenant);
        Invoice invoice = new Invoice();
        invoice.setTenant(tenant);
        invoice.setCustomer(customer);
        invoice.setInvoiceNumber("INV-2026-001");
        Payment payment = new Payment();
        payment.setTenant(tenant);
        payment.setInvoice(invoice);
        payment.setCheckoutUrl("https://checkout.stripe.test/session");

        Notification pendingNotification = new Notification();
        pendingNotification.setId(notificationId);
        pendingNotification.setTenant(tenant);
        pendingNotification.setCustomer(customer);
        pendingNotification.setInvoice(invoice);
        pendingNotification.setPayment(payment);
        pendingNotification.setType("PAYMENT_LINK");
        pendingNotification.setRecipientEmail("customer@example.com");
        pendingNotification.setStatus("PENDING");
        return pendingNotification;
    }
}
