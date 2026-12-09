package com.rally.rally.repository;

import com.rally.rally.domain.OpenRole;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OpenRoleRepository extends JpaRepository<OpenRole, UUID> {

    Optional<OpenRole> findByIdAndRallyId(UUID id, UUID rallyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM OpenRole r WHERE r.id = :id AND r.rally.id = :rallyId")
    Optional<OpenRole> findByIdAndRallyIdForUpdate(@Param("id") UUID id, @Param("rallyId") UUID rallyId);

    List<OpenRole> findAllByIdIn(Collection<UUID> ids);
}
