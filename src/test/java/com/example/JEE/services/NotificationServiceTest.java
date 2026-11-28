package com.example.JEE.services;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.JEE.dao.NotificationDao;
import com.example.JEE.dao.PaymentDao;
import com.example.JEE.entity.Customer;
import com.example.JEE.entity.Invoice;
import com.example.JEE.entity.Notification;
import com.example.JEE.entity.Payment;
import com.example.JEE.entity.Tenant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {
    @Mock
    private NotificationDao notificationDao;

    @Mock
    private PaymentDao paymentDao;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID paymentId = UUID.randomUUID();
    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationService(notificationDao, paymentDao);

        Tenant tenant = new Tenant();
        tenant.setId(tenantId);
        Customer customer = new Customer();
        customer.setTenant(tenant);
        customer.setEmail("customer@example.com");
        Invoice invoice = new Invoice();
        invoice.setTenant(tenant);
        invoice.setCustomer(customer);
        Payment payment = new Payment();
        payment.setId(paymentId);
        payment.setTenant(tenant);
        payment.setInvoice(invoice);
        payment.setStatus("PENDING");
        payment.setStripeCheckoutSessionId("cs_test_123");
        payment.setCheckoutUrl("https://checkout.stripe.test/session");

        when(paymentDao.findByTenantIdAndPaymentIdForUpdate(tenantId, paymentId))
                .thenReturn(java.util.Optional.of(payment));
        when(notificationDao.existsByTenant_IdAndPayment_IdAndType(
                tenantId, paymentId, "PAYMENT_LINK"))
                .thenReturn(false, true);
    }

    @Test
    void queuesOnlyOnePaymentLinkNotificationForAnAttempt() {
        notificationService.queuePaymentLink(tenantId, paymentId);
        notificationService.queuePaymentLink(tenantId, paymentId);

        verify(notificationDao, times(1)).save(any(Notification.class));
    }
}
