package com.example.JEE.dao;

import com.example.JEE.entity.Customer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerDao extends JpaRepository<Customer, UUID> {
    List<Customer> findAllByTenant_Id(UUID tenantId);
    List<Customer> findAllByTenant_IdAndStatus(UUID tenantId, String status);
    Optional<Customer> findByTenant_IdAndId(UUID tenantId, UUID id);
    Optional<Customer> findByTenant_IdAndEmailIgnoreCase(UUID tenantId, String email);
    boolean existsByTenant_IdAndEmailIgnoreCase(UUID tenantId, String email);
}
