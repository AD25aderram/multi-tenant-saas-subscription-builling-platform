package com.example.JEE.dao;

import com.example.JEE.entity.Customer;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerDao extends JpaRepository<Customer, UUID> {
    List<Customer> findAllByTenant_Id(UUID tenantId);
    List<Customer> findAllByTenant_IdOrderByCreatedAtDesc(UUID tenantId);
    List<Customer> findAllByTenant_IdAndStatus(UUID tenantId, String status);
    Optional<Customer> findByTenant_IdAndId(UUID tenantId, UUID id);
    Optional<Customer> findByTenant_IdAndEmailIgnoreCase(UUID tenantId, String email);
    boolean existsByTenant_IdAndEmailIgnoreCase(UUID tenantId, String email);
    boolean existsByTenant_IdAndEmailIgnoreCaseAndIdNot(
            UUID tenantId, String email, UUID excludedCustomerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.tenant.id = :tenantId and c.id = :customerId")
    Optional<Customer> findByTenantIdAndCustomerIdForUpdate(
            @Param("tenantId") UUID tenantId,
            @Param("customerId") UUID customerId);
}
