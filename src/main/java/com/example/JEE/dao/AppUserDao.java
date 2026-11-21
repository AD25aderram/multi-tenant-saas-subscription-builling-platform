package com.example.JEE.dao;

import com.example.JEE.entity.AppUser;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserDao extends JpaRepository<AppUser, UUID> {
    List<AppUser> findAllByTenantId(UUID tenantId);
    Optional<AppUser> findByTenantIdAndId(UUID tenantId, UUID id);
    Optional<AppUser> findByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);
    boolean existsByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);
}
