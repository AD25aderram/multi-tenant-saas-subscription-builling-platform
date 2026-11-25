package com.example.JEE.dao;

import com.example.JEE.entity.CustomerSubscription;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerSubscriptionDao extends JpaRepository<CustomerSubscription, UUID> {
    List<CustomerSubscription> findAllByTenant_IdOrderByCreatedAtDesc(UUID tenantId);
    List<CustomerSubscription> findAllByTenant_IdAndCustomer_Id(UUID tenantId, UUID customerId);
    List<CustomerSubscription> findAllByTenant_IdAndStatus(UUID tenantId, String status);
    Optional<CustomerSubscription> findByTenant_IdAndId(UUID tenantId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CustomerSubscription s where s.tenant.id = :tenantId and s.id = :subscriptionId")
    Optional<CustomerSubscription> findByTenantIdAndSubscriptionIdForUpdate(
            @Param("tenantId") UUID tenantId,
            @Param("subscriptionId") UUID subscriptionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CustomerSubscription s where s.tenant.id = :tenantId and s.status = 'ACTIVE' and s.nextBillingDate <= :now")
    List<CustomerSubscription> findDueForBilling(@Param("tenantId") UUID tenantId, @Param("now") Instant now);
}
