package com.example.JEE.dao;

import com.example.JEE.entity.TenantPaymentAccount;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface TenantPaymentAccountDao extends JpaRepository<TenantPaymentAccount, UUID> {
    Optional<TenantPaymentAccount> findByTenant_Id(UUID tenantId);
    Optional<TenantPaymentAccount> findByStripeAccountId(String stripeAccountId);

    @Query("select a.tenant.id from TenantPaymentAccount a "
            + "where a.stripeAccountId is not null and a.onboardingStatus <> 'COMPLETE'")
    List<UUID> findTenantIdsNeedingOnboardingSync();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from TenantPaymentAccount a join fetch a.tenant where a.tenant.id = :tenantId")
    Optional<TenantPaymentAccount> findByTenantIdForUpdate(@Param("tenantId") UUID tenantId);
}
