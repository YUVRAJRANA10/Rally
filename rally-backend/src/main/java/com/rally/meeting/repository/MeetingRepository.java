package com.rally.meeting.repository;

import com.rally.meeting.domain.Meeting;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingRepository extends JpaRepository<Meeting, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Meeting m WHERE m.id = :id")
    Optional<Meeting> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Meeting m WHERE m.rallyId = :rallyId AND m.active = true")
    Optional<Meeting> findActiveByRallyIdForUpdate(@Param("rallyId") UUID rallyId);

    Optional<Meeting> findFirstByRallyIdAndActiveTrueOrderByStartedAtDesc(UUID rallyId);

    List<Meeting> findAllByRallyIdOrderByStartedAtDesc(UUID rallyId);

    List<Meeting> findAllByActiveTrue();
}
