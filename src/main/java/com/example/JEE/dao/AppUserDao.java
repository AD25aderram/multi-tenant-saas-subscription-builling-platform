package com.example.JEE.dao;

import com.example.JEE.entity.AppUser;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserDao extends JpaRepository<AppUser, UUID> {
    List<AppUser> findAllByTenant_Id(UUID tenantId);
    Optional<AppUser> findByTenant_IdAndId(UUID tenantId, UUID id);
    Optional<AppUser> findByTenant_IdAndEmailIgnoreCase(UUID tenantId, String email);
    boolean existsByTenant_IdAndEmailIgnoreCase(UUID tenantId, String email);
}
