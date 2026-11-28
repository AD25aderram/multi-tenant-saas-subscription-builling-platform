package com.example.JEE.dao;

import com.example.JEE.entity.PasswordResetToken;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetTokenDao extends JpaRepository<PasswordResetToken, UUID> {
    boolean existsByUser_IdAndCreatedAtAfter(UUID userId, Instant createdAfter);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select resetToken from PasswordResetToken resetToken
            join fetch resetToken.user
            where resetToken.tokenHash = :tokenHash
                and resetToken.usedAt is null
                and resetToken.expiresAt > :now
            """)
    Optional<PasswordResetToken> findValidTokenForUpdate(
            @Param("tokenHash") String tokenHash, @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("""
            update PasswordResetToken resetToken
            set resetToken.usedAt = :usedAt
            where resetToken.user.id = :userId and resetToken.usedAt is null
            """)
    int invalidateUnusedByUserId(
            @Param("userId") UUID userId, @Param("usedAt") Instant usedAt);
}
