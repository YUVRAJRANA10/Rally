package com.rally.chat.repository;

import com.rally.chat.domain.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    Optional<Message> findByIdAndRallyIdAndDeletedFalse(UUID id, UUID rallyId);

    Page<Message> findAllByRallyIdAndDeletedFalseOrderByCreatedAtDescIdDesc(UUID rallyId, Pageable pageable);

    @Query("SELECT m FROM Message m WHERE m.rallyId = :rallyId AND m.deleted = false AND m.createdAt < :before " +
            "ORDER BY m.createdAt DESC, m.id DESC")
    Page<Message> findBeforeCursor(
            @Param("rallyId") UUID rallyId,
            @Param("before") Instant before,
            Pageable pageable);

    @Query("SELECT m FROM Message m WHERE m.rallyId = :rallyId AND m.deleted = false AND m.createdAt > :since " +
            "ORDER BY m.createdAt ASC, m.id ASC")
    List<Message> findSinceTimestamp(
            @Param("rallyId") UUID rallyId,
            @Param("since") Instant since);

    long countByRallyIdAndDeletedFalseAndCreatedAtAfter(UUID rallyId, Instant after);

    long countByRallyIdAndDeletedFalse(UUID rallyId);
}
