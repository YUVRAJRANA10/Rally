package com.rally.profile.repository;

import com.rally.profile.domain.UserProfile;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProfileRepository extends JpaRepository<UserProfile, UUID> {

    @EntityGraph(attributePaths = "skills")
    Optional<UserProfile> findWithSkillsByUserId(UUID userId);

    @EntityGraph(attributePaths = "skills")
    Optional<UserProfile> findWithSkillsByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCaseAndUserIdNot(String username, UUID userId);

    @Query("""
            SELECT p FROM UserProfile p
            WHERE p.userId <> :excludeUserId
              AND LOWER(p.username) LIKE LOWER(CONCAT('%', :query, '%'))
            ORDER BY CASE WHEN LOWER(p.username) = LOWER(:query) THEN 0
                          WHEN LOWER(p.username) LIKE LOWER(CONCAT(:query, '%')) THEN 1
                          ELSE 2 END,
                     p.username ASC
            """)
    List<UserProfile> searchByUsername(
            @Param("excludeUserId") UUID excludeUserId,
            @Param("query") String query,
            Pageable pageable
    );

    List<UserProfile> findByUserIdNotAndDisplayNameContainingIgnoreCaseOrderByDisplayNameAsc(
            UUID excludeUserId,
            String displayName,
            Pageable pageable
    );

    @EntityGraph(attributePaths = "skills")
    List<UserProfile> findAllWithSkillsByUserIdInOrderByDisplayNameAsc(Collection<UUID> userIds);
}
