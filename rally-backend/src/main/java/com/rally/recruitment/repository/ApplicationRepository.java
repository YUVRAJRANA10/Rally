package com.rally.recruitment.repository;

import com.rally.recruitment.domain.Application;
import com.rally.recruitment.domain.ApplicationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationRepository extends JpaRepository<Application, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Application a WHERE a.id = :id AND a.rallyId = :rallyId")
    Optional<Application> findByIdAndRallyIdForUpdate(
            @Param("id") UUID id,
            @Param("rallyId") UUID rallyId);

    Optional<Application> findByIdAndRallyId(UUID id, UUID rallyId);

    boolean existsByRallyIdAndApplicantIdAndStatus(UUID rallyId, UUID applicantId, ApplicationStatus status);

    List<Application> findAllByRallyIdOrderByCreatedAtDesc(UUID rallyId);

    List<Application> findAllByRallyIdAndStatusOrderByCreatedAtDesc(UUID rallyId, ApplicationStatus status);

    List<Application> findAllByApplicantIdOrderByCreatedAtDesc(UUID applicantId);
}
