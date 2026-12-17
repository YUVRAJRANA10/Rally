package com.rally.profile.service;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Port allowing the profile module to verify active user accounts and match exact emails
 * without creating a dependency cycle onto the auth module.
 */
public interface ActiveUserLookup {

    Optional<UUID> findActiveUserIdByEmail(String normalizedEmail);

    Set<UUID> findActiveUserIdsIn(Collection<UUID> userIds);
}
