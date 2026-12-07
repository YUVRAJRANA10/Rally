package com.rally.membership.repository;

import com.rally.membership.domain.MemberRole;
import com.rally.membership.domain.Membership;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MembershipRepository extends JpaRepository<Membership, UUID> {

    boolean existsByRallyIdAndUserIdAndLeftAtIsNull(UUID rallyId, UUID userId);

    boolean existsByRallyIdAndUserIdAndRoleAndLeftAtIsNull(UUID rallyId, UUID userId, MemberRole role);

    Optional<Membership> findByRallyIdAndUserIdAndLeftAtIsNull(UUID rallyId, UUID userId);

    List<Membership> findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(UUID rallyId);

    List<Membership> findAllByUserIdAndLeftAtIsNullOrderByJoinedAtDesc(UUID userId);
}
