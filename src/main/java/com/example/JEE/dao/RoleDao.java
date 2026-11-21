package com.example.JEE.dao;

import com.example.JEE.entity.Role;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleDao extends JpaRepository<Role, UUID> {
    Optional<Role> findByName(String name);
}
