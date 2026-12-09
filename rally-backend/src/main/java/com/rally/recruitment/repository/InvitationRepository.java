package com.rally.recruitment.repository;

import com.rally.recruitment.domain.Invitation;
import com.rally.recruitment.domain.InvitationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    @Query("SELECT i.rallyId FROM Invitation i WHERE i.id = :id")
    Optional<UUID> findRallyIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Invitation i WHERE i.id = :id")
    Optional<Invitation> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Invitation i WHERE i.id = :id AND i.rallyId = :rallyId")
    Optional<Invitation> findByIdAndRallyIdForUpdate(
            @Param("id") UUID id,
            @Param("rallyId") UUID rallyId);

    Optional<Invitation> findByRallyIdAndInviteeIdAndStatus(
            UUID rallyId,
            UUID inviteeId,
            InvitationStatus status);

    List<Invitation> findAllByRallyIdOrderByCreatedAtDesc(UUID rallyId);

    List<Invitation> findAllByRallyIdAndStatusOrderByCreatedAtDesc(UUID rallyId, InvitationStatus status);

    List<Invitation> findAllByInviteeIdOrderByCreatedAtDesc(UUID inviteeId);

    List<Invitation> findAllByInviteeIdAndStatusOrderByCreatedAtDesc(UUID inviteeId, InvitationStatus status);
}
