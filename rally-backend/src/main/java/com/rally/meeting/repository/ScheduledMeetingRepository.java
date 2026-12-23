package com.rally.meeting.repository;

import com.rally.meeting.domain.ScheduledMeeting;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScheduledMeetingRepository extends JpaRepository<ScheduledMeeting, UUID> {

    List<ScheduledMeeting> findAllByRallyIdOrderByScheduledAtAsc(UUID rallyId);

    Optional<ScheduledMeeting> findByIdAndRallyId(UUID id, UUID rallyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sm FROM ScheduledMeeting sm WHERE sm.id = :id AND sm.rallyId = :rallyId")
    Optional<ScheduledMeeting> findByIdAndRallyIdForUpdate(
            @Param("id") UUID id,
            @Param("rallyId") UUID rallyId);
}
