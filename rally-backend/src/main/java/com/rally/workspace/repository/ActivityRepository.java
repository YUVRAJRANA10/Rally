package com.rally.workspace.repository;

import com.rally.workspace.domain.ActivityEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ActivityRepository extends JpaRepository<ActivityEvent, UUID> {

    Page<ActivityEvent> findAllByRallyIdOrderByCreatedAtDesc(UUID rallyId, Pageable pageable);
}
