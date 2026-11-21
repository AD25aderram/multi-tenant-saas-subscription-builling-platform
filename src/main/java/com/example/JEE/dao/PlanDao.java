package com.example.JEE.dao;

import com.example.JEE.entity.Plan;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanDao extends JpaRepository<Plan, UUID> {
    List<Plan> findAllByTenantId(UUID tenantId);
    List<Plan> findAllByTenantIdAndActive(UUID tenantId, boolean active);
    Optional<Plan> findByTenantIdAndId(UUID tenantId, UUID id);
}
