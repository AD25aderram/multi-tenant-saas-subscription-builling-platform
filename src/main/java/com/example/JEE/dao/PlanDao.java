package com.example.JEE.dao;

import com.example.JEE.entity.Plan;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanDao extends JpaRepository<Plan, UUID> {
    List<Plan> findAllByTenant_Id(UUID tenantId);
    List<Plan> findAllByTenant_IdAndActive(UUID tenantId, boolean active);
    Optional<Plan> findByTenant_IdAndId(UUID tenantId, UUID id);
}
