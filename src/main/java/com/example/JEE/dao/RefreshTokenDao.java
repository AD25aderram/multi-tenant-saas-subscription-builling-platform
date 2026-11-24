package com.example.JEE.dao;

import com.example.JEE.entity.RefreshToken;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefreshTokenDao extends JpaRepository<RefreshToken, UUID> {
    Optional<RefreshToken> findByTokenHash(String tokenHash);
    List<RefreshToken> findAllByUser_IdAndRevokedAtIsNullAndExpiresAtAfter(UUID userId, Instant now);
    int deleteAllByUser_IdAndRevokedAtIsNotNull(UUID userId);
}
