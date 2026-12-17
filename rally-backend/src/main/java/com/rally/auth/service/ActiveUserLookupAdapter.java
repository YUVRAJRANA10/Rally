package com.rally.auth.service;

import com.rally.auth.repository.UserRepository;
import com.rally.profile.service.ActiveUserLookup;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
public class ActiveUserLookupAdapter implements ActiveUserLookup {

    private final UserRepository userRepository;

    public ActiveUserLookupAdapter(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public Optional<UUID> findActiveUserIdByEmail(String normalizedEmail) {
        return userRepository.findActiveIdByEmail(normalizedEmail);
    }

    @Override
    public Set<UUID> findActiveUserIdsIn(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Set.of();
        }
        return userRepository.findActiveIdsIn(userIds);
    }
}
