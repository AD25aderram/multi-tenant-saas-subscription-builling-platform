package com.example.JEE.dao;

import com.example.JEE.entity.Notification;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationDao extends JpaRepository<Notification, UUID> {
    List<Notification> findAllByTenant_IdAndCustomer_IdOrderByCreatedAtDesc(UUID tenantId, UUID customerId);
    List<Notification> findAllByStatusOrderByCreatedAtAsc(String status);
    List<Notification> findAllByTenant_IdAndInvoice_Id(UUID tenantId, UUID invoiceId);
    boolean existsByTenant_IdAndPayment_IdAndType(
            UUID tenantId, UUID paymentId, String type);
}
