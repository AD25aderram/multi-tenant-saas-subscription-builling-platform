package com.example.JEE.dao;

import com.example.JEE.entity.TenantPaymentAccount;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantPaymentAccountDao extends JpaRepository<TenantPaymentAccount, UUID> {
    Optional<TenantPaymentAccount> findByTenant_Id(UUID tenantId);
    Optional<TenantPaymentAccount> findByStripeAccountId(String stripeAccountId);
}
