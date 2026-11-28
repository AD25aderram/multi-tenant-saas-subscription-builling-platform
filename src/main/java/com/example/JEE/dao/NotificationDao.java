package com.example.JEE.dao;

import com.example.JEE.entity.Notification;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationDao extends JpaRepository<Notification, UUID> {
    List<Notification> findAllByTenant_IdAndCustomer_IdOrderByCreatedAtDesc(UUID tenantId, UUID customerId);
    List<Notification> findAllByStatusOrderByCreatedAtAsc(String status);
    List<Notification> findAllByTenant_IdAndInvoice_Id(UUID tenantId, UUID invoiceId);
    boolean existsByTenant_IdAndPayment_IdAndType(
            UUID tenantId, UUID paymentId, String type);

    @Query("""
            select n.id from Notification n
            where n.status = 'PENDING' and n.type = 'PAYMENT_LINK'
            order by n.createdAt
            """)
    List<UUID> findPendingPaymentLinkIds(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.id = :notificationId")
    Optional<Notification> findByIdForUpdate(@Param("notificationId") UUID notificationId);
}
