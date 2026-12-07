package com.rally.membership.service;

import com.rally.membership.domain.MemberRole;
import com.rally.membership.repository.MembershipRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service("rallyAuthz")
public class RallyAuthorizationService {

    private final MembershipRepository membershipRepository;

    public RallyAuthorizationService(MembershipRepository membershipRepository) {
        this.membershipRepository = membershipRepository;
    }

    @Transactional(readOnly = true)
    public boolean isActiveMember(UUID rallyId, Object principal) {
        UUID userId = extractUserId(principal);
        if (userId == null) {
            return false;
        }
        return membershipRepository.existsByRallyIdAndUserIdAndLeftAtIsNull(rallyId, userId);
    }

    @Transactional(readOnly = true)
    public boolean isOwner(UUID rallyId, Object principal) {
        UUID userId = extractUserId(principal);
        if (userId == null) {
            return false;
        }
        return membershipRepository.existsByRallyIdAndUserIdAndRoleAndLeftAtIsNull(
                rallyId, userId, MemberRole.OWNER);
    }

    private UUID extractUserId(Object principal) {
        if (principal instanceof UUID uuid) {
            return uuid;
        }
        if (principal instanceof String str) {
            try {
                return UUID.fromString(str);
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }
}
