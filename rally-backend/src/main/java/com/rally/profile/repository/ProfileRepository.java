package com.rally.profile.repository;

import com.rally.profile.domain.UserProfile;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ProfileRepository extends JpaRepository<UserProfile, UUID> {

    @EntityGraph(attributePaths = "skills")
    Optional<UserProfile> findWithSkillsByUserId(UUID userId);
}
