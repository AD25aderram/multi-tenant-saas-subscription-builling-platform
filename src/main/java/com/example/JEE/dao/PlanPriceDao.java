package com.example.JEE.dao;

import com.example.JEE.entity.PlanPrice;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanPriceDao extends JpaRepository<PlanPrice, UUID> {
    List<PlanPrice> findAllByTenant_IdAndPlan_IdOrderByEffectiveFromDesc(UUID tenantId, UUID planId);
    @Query("select p from PlanPrice p where p.tenant.id = :tenantId and p.plan.id = :planId and p.effectiveFrom <= :at and (p.effectiveUntil is null or p.effectiveUntil > :at) order by p.effectiveFrom desc")
    List<PlanPrice> findEffectivePrices(@Param("tenantId") UUID tenantId, @Param("planId") UUID planId, @Param("at") Instant at);
    Optional<PlanPrice> findByTenant_IdAndId(UUID tenantId, UUID id);
}
