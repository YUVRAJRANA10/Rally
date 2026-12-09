package com.rally.membership.repository;

import com.rally.membership.domain.MemberRole;
import com.rally.membership.domain.Membership;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MembershipRepository extends JpaRepository<Membership, UUID> {

    boolean existsByRallyIdAndUserIdAndLeftAtIsNull(UUID rallyId, UUID userId);

    boolean existsByRallyIdAndUserIdAndRoleAndLeftAtIsNull(UUID rallyId, UUID userId, MemberRole role);

    Optional<Membership> findByRallyIdAndUserIdAndLeftAtIsNull(UUID rallyId, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Membership m WHERE m.rallyId = :rallyId AND m.userId = :userId AND m.leftAt IS NULL")
    Optional<Membership> findActiveByRallyIdAndUserIdForUpdate(
            @Param("rallyId") UUID rallyId,
            @Param("userId") UUID userId);

    List<Membership> findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(UUID rallyId);

    List<Membership> findAllByUserIdAndLeftAtIsNullOrderByJoinedAtDesc(UUID userId);
}
