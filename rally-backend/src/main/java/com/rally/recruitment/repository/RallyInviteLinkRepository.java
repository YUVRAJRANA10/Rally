package com.rally.recruitment.repository;

import com.rally.recruitment.domain.RallyInviteLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RallyInviteLinkRepository extends JpaRepository<RallyInviteLink, UUID> {

    Optional<RallyInviteLink> findByRallyIdAndActiveTrue(UUID rallyId);

    Optional<RallyInviteLink> findByTokenAndActiveTrue(String token);
}
