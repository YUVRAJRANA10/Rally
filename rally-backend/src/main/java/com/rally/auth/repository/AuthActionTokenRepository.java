package com.rally.auth.repository;

import com.rally.auth.domain.AuthActionToken;
import com.rally.auth.domain.AuthActionTokenType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuthActionTokenRepository extends JpaRepository<AuthActionToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM AuthActionToken t " +
           "WHERE t.userId = :userId AND t.tokenType = :tokenType AND t.consumedAt IS NULL " +
           "ORDER BY t.createdAt DESC")
    List<AuthActionToken> findActiveForUpdate(
            @Param("userId") UUID userId,
            @Param("tokenType") AuthActionTokenType tokenType);

    @Modifying
    @Query("UPDATE AuthActionToken t SET t.consumedAt = :now " +
           "WHERE t.userId = :userId AND t.tokenType = :tokenType AND t.consumedAt IS NULL")
    int consumeAllPending(
            @Param("userId") UUID userId,
            @Param("tokenType") AuthActionTokenType tokenType,
            @Param("now") Instant now);
}
