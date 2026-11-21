package com.example.JEE.dao;

import com.example.JEE.entity.Notification;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationDao extends JpaRepository<Notification, UUID> {
    List<Notification> findAllByTenantIdAndCustomerIdOrderByCreatedAtDesc(UUID tenantId, UUID customerId);
    List<Notification> findAllByStatusOrderByCreatedAtAsc(String status);
    List<Notification> findAllByTenantIdAndInvoiceId(UUID tenantId, UUID invoiceId);
}
