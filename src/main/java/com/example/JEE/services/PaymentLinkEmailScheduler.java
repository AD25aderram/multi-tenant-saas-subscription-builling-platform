package com.example.JEE.services;

import com.example.JEE.dao.NotificationDao;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.email", name = "enabled", havingValue = "true")
public class PaymentLinkEmailScheduler {
    private static final int BATCH_SIZE = 50;

    private final NotificationDao notificationDao;
    private final NotificationDeliveryService notificationDeliveryService;

    public PaymentLinkEmailScheduler(
            NotificationDao notificationDao,
            NotificationDeliveryService notificationDeliveryService) {
        this.notificationDao = notificationDao;
        this.notificationDeliveryService = notificationDeliveryService;
    }

    @Scheduled(fixedDelayString = "${app.email.poll-interval-ms:30000}")
    public void deliverPendingPaymentLinks() {
        for (UUID notificationId : notificationDao.findPendingPaymentLinkIds(
                PageRequest.of(0, BATCH_SIZE))) {
            notificationDeliveryService.deliver(notificationId);
        }
    }
}
