package com.rally.rally.repository;

import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RallyRepository extends JpaRepository<Rally, UUID>, JpaSpecificationExecutor<Rally> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Rally r WHERE r.id = :id")
    Optional<Rally> findByIdForUpdate(@Param("id") UUID id);

    @Query("SELECT r.status FROM Rally r WHERE r.id = :id")
    Optional<RallyStatus> findStatusById(@Param("id") UUID id);

    @Query("SELECT r.githubRepo FROM Rally r WHERE r.id = :id")
    Optional<String> findGithubRepoById(@Param("id") UUID id);

    @Modifying
    @Query("UPDATE Rally r SET r.recruitmentStatus = com.rally.rally.domain.RecruitmentStatus.CLOSED, " +
           "r.updatedAt = :now " +
           "WHERE r.status = com.rally.rally.domain.RallyStatus.ACTIVE " +
           "AND r.recruitmentStatus = com.rally.rally.domain.RecruitmentStatus.OPEN " +
           "AND r.recruitmentDeadline IS NOT NULL AND r.recruitmentDeadline <= :now")
    int closeExpiredOpenRecruitments(@Param("now") Instant now);
}
