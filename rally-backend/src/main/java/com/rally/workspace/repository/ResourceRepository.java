package com.rally.workspace.repository;

import com.rally.workspace.domain.Resource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ResourceRepository extends JpaRepository<Resource, UUID> {

    List<Resource> findAllByRallyIdOrderByCreatedAtDesc(UUID rallyId);

    Optional<Resource> findByIdAndRallyId(UUID id, UUID rallyId);
}
