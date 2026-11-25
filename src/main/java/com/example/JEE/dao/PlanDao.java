package com.example.JEE.dao;

import com.example.JEE.entity.Plan;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanDao extends JpaRepository<Plan, UUID> {
    List<Plan> findAllByTenant_Id(UUID tenantId);
    List<Plan> findAllByTenant_IdOrderByCreatedAtDesc(UUID tenantId);
    List<Plan> findAllByTenant_IdAndActive(UUID tenantId, boolean active);
    Optional<Plan> findByTenant_IdAndId(UUID tenantId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Plan p where p.tenant.id = :tenantId and p.id = :planId")
    Optional<Plan> findByTenantIdAndPlanIdForUpdate(
            @Param("tenantId") UUID tenantId,
            @Param("planId") UUID planId);
}
