package com.rally.membership.service;

import com.rally.membership.domain.MemberRole;
import com.rally.membership.domain.Membership;
import com.rally.membership.dto.MemberResponse;
import com.rally.membership.repository.MembershipRepository;
import com.rally.profile.service.ProfileService;
import com.rally.shared.exception.ConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MembershipService {

    private final MembershipRepository membershipRepository;
    private final ProfileService profileService;

    public MembershipService(MembershipRepository membershipRepository, ProfileService profileService) {
        this.membershipRepository = membershipRepository;
        this.profileService = profileService;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Membership createOwnerMembership(UUID rallyId, UUID ownerId) {
        Membership ownerMembership = new Membership(rallyId, ownerId, MemberRole.OWNER, null);
        return membershipRepository.save(ownerMembership);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Membership createMemberMembership(UUID rallyId, UUID userId, UUID openRoleId) {
        if (membershipRepository.existsByRallyIdAndUserIdAndLeftAtIsNull(rallyId, userId)) {
            throw new ConflictException("User is already an active member of this rally");
        }
        try {
            return membershipRepository.saveAndFlush(new Membership(rallyId, userId, MemberRole.MEMBER, openRoleId));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("User is already an active member of this rally");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Membership> lockActiveMembership(UUID rallyId, UUID userId) {
        return membershipRepository.findActiveByRallyIdAndUserIdForUpdate(rallyId, userId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID deactivateMembership(Membership membership, String departureReason) {
        membership.markDeparted(Instant.now(), departureReason);
        membershipRepository.saveAndFlush(membership);
        return membership.getOpenRoleId();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void transferOwnership(UUID rallyId, UUID currentOwnerId, UUID newOwnerId) {
        if (currentOwnerId.equals(newOwnerId)) {
            throw new ConflictException("You are already the owner of this rally");
        }
        Membership currentOwner = lockActiveMembership(rallyId, currentOwnerId)
                .orElseThrow(() -> new ConflictException("Current owner membership is missing"));
        Membership nextOwner = lockActiveMembership(rallyId, newOwnerId)
                .orElseThrow(() -> new ConflictException("Selected user must be an active member of this rally"));

        currentOwner.setRole(MemberRole.MEMBER);
        nextOwner.setRole(MemberRole.OWNER);
        membershipRepository.saveAndFlush(currentOwner);
        membershipRepository.saveAndFlush(nextOwner);
    }

    @Transactional(readOnly = true)
    public boolean isActiveMember(UUID rallyId, UUID userId) {
        if (userId == null) {
            return false;
        }
        return membershipRepository.existsByRallyIdAndUserIdAndLeftAtIsNull(rallyId, userId);
    }

    @Transactional(readOnly = true)
    public List<MemberResponse> getActiveMembers(UUID rallyId) {
        List<Membership> memberships = membershipRepository.findAllByRallyIdAndLeftAtIsNullOrderByJoinedAtAsc(rallyId);
        Set<UUID> userIds = memberships.stream().map(Membership::getUserId).collect(Collectors.toSet());
        var identities = profileService.getIdentitySummariesByUserIds(userIds);

        return memberships.stream()
                .map(m -> {
                    var profile = identities.get(m.getUserId());
                    return new MemberResponse(
                            m.getUserId(),
                            profile != null ? profile.displayName() : "Unknown",
                            profile != null ? profile.username() : null,
                            profile != null ? profile.avatarUrl() : null,
                            m.getRole(),
                            m.getJoinedAt()
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UUID> getActiveRallyIdsForUser(UUID userId) {
        return membershipRepository.findAllByUserIdAndLeftAtIsNullOrderByJoinedAtDesc(userId).stream()
                .map(Membership::getRallyId)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<Instant> getLastReadAt(UUID rallyId, UUID userId) {
        return membershipRepository.findByRallyIdAndUserIdAndLeftAtIsNull(rallyId, userId)
                .map(Membership::getLastReadAt);
    }

    @Transactional
    public Instant markChatRead(UUID rallyId, UUID userId) {
        Membership membership = membershipRepository.findByRallyIdAndUserIdAndLeftAtIsNull(rallyId, userId)
                .orElseThrow(() -> new ConflictException("Active membership required to mark chat read"));
        Instant now = Instant.now();
        membership.updateLastReadAt(now);
        membershipRepository.saveAndFlush(membership);
        return now;
    }
}
