package com.example.JEE.dao;

import com.example.JEE.entity.UserRole;
import com.example.JEE.entity.UserRoleId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRoleDao extends JpaRepository<UserRole, UserRoleId> {
    List<UserRole> findAllByUser_Id(UUID userId);
    void deleteAllByUser_Id(UUID userId);
}
