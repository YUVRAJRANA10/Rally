package com.rally.profile.service;

import com.rally.profile.domain.UserProfile;
import com.rally.profile.repository.ProfileRepository;
import com.rally.shared.exception.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ProfileService {

    private final ProfileRepository profileRepository;

    public ProfileService(ProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    /**
     * Creates the initial profile for a newly registered user within the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public UserProfile createInitialProfile(UUID userId, String displayName) {
        UserProfile profile = new UserProfile(userId, displayName);
        return profileRepository.save(profile);
    }

    @Transactional(readOnly = true)
    public String getDisplayName(UUID userId) {
        return profileRepository.findById(userId)
                .map(UserProfile::getDisplayName)
                .orElseThrow(() -> new NotFoundException("Profile not found for user: " + userId));
    }
}
