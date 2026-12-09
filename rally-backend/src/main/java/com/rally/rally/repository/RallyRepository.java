package com.rally.rally.repository;

import com.rally.rally.domain.Rally;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface RallyRepository extends JpaRepository<Rally, UUID>, JpaSpecificationExecutor<Rally> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Rally r WHERE r.id = :id")
    Optional<Rally> findByIdForUpdate(@Param("id") UUID id);
}
