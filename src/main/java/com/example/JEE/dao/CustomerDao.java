package com.example.JEE.dao;

import com.example.JEE.entity.Customer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerDao extends JpaRepository<Customer, UUID> {
    List<Customer> findAllByTenantId(UUID tenantId);
    List<Customer> findAllByTenantIdAndStatus(UUID tenantId, String status);
    Optional<Customer> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<Customer> findByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);
    boolean existsByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);
}
