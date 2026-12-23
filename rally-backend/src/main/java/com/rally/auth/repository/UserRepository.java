package com.rally.auth.repository;

import com.rally.auth.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("SELECT u.id FROM User u WHERE u.email = :email AND u.active = true")
    Optional<UUID> findActiveIdByEmail(@Param("email") String email);

    @Query("SELECT u.id FROM User u WHERE u.id IN :ids AND u.active = true")
    Set<UUID> findActiveIdsIn(@Param("ids") Collection<UUID> ids);

    List<User> findAllByIdInAndActiveTrue(Collection<UUID> ids);
}
