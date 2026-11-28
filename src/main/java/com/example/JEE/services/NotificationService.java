package com.example.JEE.services;

import com.example.JEE.dao.NotificationDao;
import com.example.JEE.dao.PaymentDao;
import com.example.JEE.entity.Notification;
import com.example.JEE.entity.Payment;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private static final String PAYMENT_LINK = "PAYMENT_LINK";

    private final NotificationDao notificationDao;
    private final PaymentDao paymentDao;

    public NotificationService(
            NotificationDao notificationDao,
            PaymentDao paymentDao) {
        this.notificationDao = notificationDao;
        this.paymentDao = paymentDao;
    }

    @Transactional
    public void queuePaymentLink(UUID tenantId, UUID paymentId) {
        Payment payment = paymentDao.findByTenantIdAndPaymentIdForUpdate(tenantId, paymentId)
                .orElseThrow(() -> new BusinessResourceNotFoundException(
                        "Payment attempt was not found"));
        if (!"PENDING".equals(payment.getStatus())
                || payment.getCheckoutUrl() == null
                || payment.getStripeCheckoutSessionId() == null) {
            throw new BusinessRuleViolationException(
                    "A pending payment attempt with a Checkout URL is required");
        }
        if (notificationDao.existsByTenant_IdAndPayment_IdAndType(
                tenantId, paymentId, PAYMENT_LINK)) {
            return;
        }

        Notification notification = new Notification();
        notification.setTenant(payment.getTenant());
        notification.setCustomer(payment.getInvoice().getCustomer());
        notification.setInvoice(payment.getInvoice());
        notification.setPayment(payment);
        notification.setType(PAYMENT_LINK);
        notification.setRecipientEmail(payment.getInvoice().getCustomer().getEmail());
        notification.setStatus("PENDING");
        notificationDao.save(notification);
    }
}
