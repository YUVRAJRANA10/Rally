package com.rally.rally.service;

import com.rally.membership.domain.MemberRole;
import com.rally.membership.domain.Membership;
import com.rally.membership.dto.MemberResponse;
import com.rally.membership.service.MembershipService;
import com.rally.notification.domain.NotificationType;
import com.rally.notification.service.NotificationService;
import com.rally.profile.service.ProfileService;
import com.rally.rally.domain.OpenRole;
import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyMedia;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.CreateRallyRequest;
import com.rally.rally.dto.OpenRoleRequest;
import com.rally.rally.dto.RallyMediaRequest;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.dto.StarterTaskRequest;
import com.rally.rally.dto.UpdateRallyGithubRequest;
import com.rally.rally.dto.UpdateRallyRequest;
import com.rally.rally.dto.UpdateRallyStatusRequest;
import com.rally.rally.dto.UpdateRecruitmentStatusRequest;
import com.rally.rally.repository.OpenRoleRepository;
import com.rally.rally.repository.RallyRepository;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.NotFoundException;
import com.rally.task.domain.Task;
import com.rally.task.domain.TaskPriority;
import com.rally.task.repository.TaskRepository;
import com.rally.workspace.service.ActivityService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class RallyService {

    private static final int MAX_MEDIA_ITEMS = 5;
    private static final Pattern GITHUB_SLUG_PATTERN =
            Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,38}[A-Za-z0-9])?/[A-Za-z0-9._-]{1,100}$");

    private final RallyRepository rallyRepository;
    private final OpenRoleRepository openRoleRepository;
    private final MembershipService membershipService;
    private final ProfileService profileService;
    private final NotificationService notificationService;
    private final ActivityService activityService;
    private final RallyMapper rallyMapper;
    private final TaskRepository taskRepository;

    public RallyService(
            RallyRepository rallyRepository,
            OpenRoleRepository openRoleRepository,
            MembershipService membershipService,
            ProfileService profileService,
            NotificationService notificationService,
            ActivityService activityService,
            RallyMapper rallyMapper,
            TaskRepository taskRepository) {
        this.rallyRepository = rallyRepository;
        this.openRoleRepository = openRoleRepository;
        this.membershipService = membershipService;
        this.profileService = profileService;
        this.notificationService = notificationService;
        this.activityService = activityService;
        this.rallyMapper = rallyMapper;
        this.taskRepository = taskRepository;
    }

    @Transactional
    public RallyResponse createRally(UUID ownerId, CreateRallyRequest request) {
        validateDeadlines(request.recruitmentDeadline(), request.projectDeadline());
        validateRoleSkills(request.openRoles());

        boolean isPublic = request.isPublic() == null || request.isPublic();
        Rally rally = new Rally(
                ownerId,
                request.title().trim(),
                request.description().trim(),
                request.category(),
                request.maxMembers(),
                request.recruitmentDeadline(),
                request.projectDeadline(),
                isPublic
        );
        rally.setLogoUrl(normalizeHttpImageUrl(request.logoUrl(), "Logo URL"));
        rally.setGithubRepo(normalizeGithubRepoSlug(request.githubRepoUrl()));

        attachOpenRoles(rally, request.openRoles());
        attachMediaItems(rally, request.mediaItems());
        Rally saved = rallyRepository.saveAndFlush(rally);

        membershipService.createOwnerMembership(saved.getId(), ownerId);
        seedStarterTasks(saved.getId(), ownerId, request.starterTasks());
        List<MemberResponse> members = membershipService.getActiveMembers(saved.getId());
        return rallyMapper.toDetailResponse(saved, ownerId, members);
    }

    private void seedStarterTasks(UUID rallyId, UUID ownerId, List<StarterTaskRequest> starterTasks) {
        if (starterTasks == null || starterTasks.isEmpty()) {
            return;
        }
        int seededCount = 0;
        for (StarterTaskRequest req : starterTasks) {
            if (req == null || !StringUtils.hasText(req.title())) {
                continue;
            }
            String title = req.title().trim();
            String description = StringUtils.hasText(req.description()) ? req.description().trim() : null;
            TaskPriority priority = req.priority() != null ? req.priority() : TaskPriority.MEDIUM;
            taskRepository.save(new Task(
                    rallyId,
                    title,
                    description,
                    priority,
                    null,
                    ownerId,
                    null
            ));
            seededCount++;
        }
        if (seededCount > 0) {
            String actorName = profileService.getDisplayName(ownerId);
            activityService.recordEvent(
                    rallyId,
                    ownerId,
                    "STARTER_TASKS_SEEDED",
                    actorName + " initialized the workspace with " + seededCount + " starter task" + (seededCount == 1 ? "" : "s"),
                    Map.of("count", seededCount)
            );
        }
    }

    @Transactional
    public RallyResponse updateRally(UUID rallyId, UUID currentUserId, UpdateRallyRequest request) {
        Rally rally = lockRally(rallyId);

        if (rally.getStatus() == RallyStatus.ARCHIVED) {
            throw new ConflictException("Archived rallies cannot be modified");
        }
        if (request.maxMembers() < rally.getCurrentMemberCount()) {
            throw new ConflictException(
                    "Max members cannot be less than current member count (" + rally.getCurrentMemberCount() + ")");
        }

        validateDeadlines(request.recruitmentDeadline(), request.projectDeadline());
        validateRoleSkills(request.openRoles());

        rally.setTitle(request.title().trim());
        rally.setDescription(request.description().trim());
        rally.setCategory(request.category());
        rally.setMaxMembers(request.maxMembers());
        rally.setRecruitmentDeadline(request.recruitmentDeadline());
        rally.setProjectDeadline(request.projectDeadline());
        if (request.isPublic() != null) {
            rally.setPublic(request.isPublic());
        }
        rally.setLogoUrl(normalizeHttpImageUrl(request.logoUrl(), "Logo URL"));
        rally.setGithubRepo(normalizeGithubRepoSlug(request.githubRepoUrl()));

        if (rally.getCurrentMemberCount() >= rally.getMaxMembers()) {
            rally.setRecruitmentStatus(RecruitmentStatus.CLOSED);
        }

        if (request.openRoles() != null) {
            rally.getOpenRoles().clear();
            rallyRepository.flush();
            attachOpenRoles(rally, request.openRoles());
        }
        if (request.mediaItems() != null) {
            rally.getMediaItems().clear();
            rallyRepository.flush();
            attachMediaItems(rally, request.mediaItems());
        }

        Rally saved = rallyRepository.saveAndFlush(rally);
        List<MemberResponse> members = membershipService.getActiveMembers(saved.getId());
        return rallyMapper.toDetailResponse(saved, currentUserId, members);
    }

    @Transactional
    public RallyResponse updateStatus(UUID rallyId, UUID currentUserId, UpdateRallyStatusRequest request) {
        Rally rally = lockRally(rallyId);
        RallyStatus current = rally.getStatus();
        RallyStatus target = request.status();

        if (!isValidStatusTransition(current, target)) {
            throw new ConflictException("Invalid rally status transition from " + current + " to " + target);
        }

        rally.setStatus(target);
        if (target != RallyStatus.ACTIVE) {
            rally.setRecruitmentStatus(RecruitmentStatus.CLOSED);
        }

        Rally saved = rallyRepository.saveAndFlush(rally);
        List<MemberResponse> members = membershipService.getActiveMembers(saved.getId());
        return rallyMapper.toDetailResponse(saved, currentUserId, members);
    }

    @Transactional
    public RallyResponse updateRecruitmentStatus(
            UUID rallyId,
            UUID currentUserId,
            UpdateRecruitmentStatusRequest request) {
        Rally rally = lockRally(rallyId);

        if (rally.getStatus() != RallyStatus.ACTIVE) {
            throw new ConflictException("Cannot change recruitment status for a " + rally.getStatus() + " rally");
        }

        RecruitmentStatus target = request.recruitmentStatus();
        if (target == RecruitmentStatus.OPEN && rally.getCurrentMemberCount() >= rally.getMaxMembers()) {
            throw new ConflictException("Cannot open recruitment when team is already at capacity");
        }
        if (target == RecruitmentStatus.OPEN && isRecruitmentDeadlinePassed(rally)) {
            throw new ConflictException("Cannot open recruitment after the recruitment deadline has passed");
        }

        rally.setRecruitmentStatus(target);
        Rally saved = rallyRepository.saveAndFlush(rally);
        List<MemberResponse> members = membershipService.getActiveMembers(saved.getId());
        return rallyMapper.toDetailResponse(saved, currentUserId, members);
    }

    @Transactional
    public RallyResponse updateGithubRepo(
            UUID rallyId,
            UUID currentUserId,
            UpdateRallyGithubRequest request) {
        Rally rally = lockRally(rallyId);
        if (rally.getStatus() == RallyStatus.CANCELLED || rally.getStatus() == RallyStatus.ARCHIVED) {
            throw new ConflictException("Cannot change GitHub repository for a " + rally.getStatus() + " rally");
        }
        String normalizedSlug = normalizeGithubRepoSlug(request != null ? request.githubRepoUrl() : null);
        rally.setGithubRepo(normalizedSlug);
        Rally saved = rallyRepository.saveAndFlush(rally);

        var actor = profileService.getIdentitySummary(currentUserId);
        String summaryText = normalizedSlug != null
                ? actor.displayName() + " linked GitHub repository " + normalizedSlug
                : actor.displayName() + " unlinked the GitHub repository";
        activityService.recordEvent(
                saved.getId(),
                currentUserId,
                "GITHUB_REPO_UPDATED",
                summaryText,
                normalizedSlug != null ? Map.of("githubRepo", normalizedSlug) : Map.of()
        );

        List<MemberResponse> members = membershipService.getActiveMembers(saved.getId());
        return rallyMapper.toDetailResponse(saved, currentUserId, members);
    }

    @Transactional
    public RallyResponse transferOwnership(UUID rallyId, UUID currentOwnerId, UUID newOwnerUserId) {
        Rally rally = lockRally(rallyId);
        if (rally.getStatus() != RallyStatus.ACTIVE) {
            throw new ConflictException("Ownership can only be transferred while the rally is ACTIVE");
        }

        membershipService.transferOwnership(rallyId, currentOwnerId, newOwnerUserId);
        rally.setOwnerId(newOwnerUserId);
        Rally saved = rallyRepository.saveAndFlush(rally);

        var previousOwner = profileService.getIdentitySummary(currentOwnerId);
        var nextOwner = profileService.getIdentitySummary(newOwnerUserId);
        activityService.recordEvent(
                rallyId,
                currentOwnerId,
                "OWNERSHIP_TRANSFERRED",
                previousOwner.displayName() + " transferred ownership to " + nextOwner.displayName(),
                Map.of("previousOwnerId", currentOwnerId.toString(), "newOwnerId", newOwnerUserId.toString())
        );
        notificationService.createNotification(
                newOwnerUserId,
                rallyId,
                NotificationType.OWNERSHIP_TRANSFERRED,
                "You are now owner of " + saved.getTitle(),
                previousOwner.displayName() + " transferred ownership of \"" + saved.getTitle() + "\" to you.",
                Map.of("previousOwnerId", currentOwnerId.toString())
        );

        List<MemberResponse> members = membershipService.getActiveMembers(saved.getId());
        return rallyMapper.toDetailResponse(saved, currentOwnerId, members);
    }

    @Transactional
    public int closeExpiredRecruitmentDeadlines() {
        return rallyRepository.closeExpiredOpenRecruitments(Instant.now());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Rally lockRally(UUID rallyId) {
        return rallyRepository.findByIdForUpdate(rallyId)
                .orElseThrow(() -> new NotFoundException("Rally not found: " + rallyId));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public RallyMeetingContext lockRallyForMeeting(UUID rallyId) {
        Rally rally = lockRally(rallyId);
        return new RallyMeetingContext(rally.getId(), rally.getOwnerId(), rally.getTitle(), rally.getStatus());
    }

    public record RallyMeetingContext(UUID id, UUID ownerId, String title, RallyStatus status) {
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Rally lockAndValidateForRecruitment(UUID rallyId, UUID openRoleId) {
        Rally rally = lockRally(rallyId);
        validateRecruitmentOpenAndRole(rally, openRoleId);
        return rally;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void validateRecruitmentOpenAndRole(Rally rally, UUID openRoleId) {
        if (rally.getStatus() != RallyStatus.ACTIVE) {
            throw new ConflictException("Rally is not active");
        }
        if (rally.getRecruitmentStatus() != RecruitmentStatus.OPEN) {
            throw new ConflictException("Recruitment is closed for this rally");
        }
        if (isRecruitmentDeadlinePassed(rally)) {
            throw new ConflictException("Recruitment deadline has passed for this rally");
        }
        if (rally.getCurrentMemberCount() >= rally.getMaxMembers()) {
            throw new ConflictException("Team has already reached maximum capacity");
        }

        if (openRoleId != null) {
            OpenRole role = openRoleRepository.findByIdAndRallyId(openRoleId, rally.getId())
                    .orElseThrow(() -> new NotFoundException("Open role not found for this rally: " + openRoleId));
            if (role.getSlotsAvailable() <= 0) {
                throw new ConflictException("Selected open role is already filled");
            }
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void claimOpenRoleSlot(UUID rallyId, UUID openRoleId) {
        if (openRoleId == null) {
            return;
        }
        OpenRole role = openRoleRepository.findByIdAndRallyIdForUpdate(openRoleId, rallyId)
                .orElseThrow(() -> new NotFoundException("Open role not found for this rally: " + openRoleId));
        if (role.getSlotsFilled() >= role.getSlotsTotal()) {
            throw new ConflictException("Selected open role is already filled");
        }
        role.incrementSlotsFilled();
        openRoleRepository.saveAndFlush(role);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void incrementMemberCountAndCloseIfFull(Rally rally) {
        int nextCount = rally.getCurrentMemberCount() + 1;
        if (nextCount > rally.getMaxMembers()) {
            throw new ConflictException("Team has already reached maximum capacity");
        }
        rally.setCurrentMemberCount(nextCount);
        if (nextCount >= rally.getMaxMembers()) {
            rally.setRecruitmentStatus(RecruitmentStatus.CLOSED);
        }
        rallyRepository.saveAndFlush(rally);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void releaseOpenRoleSlot(UUID rallyId, UUID openRoleId) {
        if (openRoleId == null) {
            return;
        }
        openRoleRepository.findByIdAndRallyIdForUpdate(openRoleId, rallyId).ifPresent(role -> {
            if (role.getSlotsFilled() > 0) {
                role.decrementSlotsFilled();
                openRoleRepository.saveAndFlush(role);
            }
        });
    }

    @Transactional
    public void leaveRally(UUID rallyId, UUID currentUserId) {
        Rally rally = lockRally(rallyId);
        departMember(rally, currentUserId, "LEFT", "You are not an active member of this rally");
    }

    @Transactional
    public void removeMember(UUID rallyId, UUID targetUserId) {
        Rally rally = lockRally(rallyId);
        departMember(rally, targetUserId, "REMOVED", "Active member not found in this rally");
    }

    private void departMember(Rally rally, UUID userId, String departureReason, String notFoundMessage) {
        Membership membership = membershipService.lockActiveMembership(rally.getId(), userId)
                .orElseThrow(() -> new NotFoundException(notFoundMessage));
        if (membership.getRole() == MemberRole.OWNER) {
            throw new ConflictException("Rally owner cannot leave or be removed from their own rally");
        }
        UUID openRoleId = membershipService.deactivateMembership(membership, departureReason);
        releaseOpenRoleSlot(rally.getId(), openRoleId);
        int nextCount = Math.max(1, rally.getCurrentMemberCount() - 1);
        rally.setCurrentMemberCount(nextCount);
        // D5: For Version 1, do not automatically reopen recruitment on member departure.
        rallyRepository.saveAndFlush(rally);

        String memberName = profileService.getDisplayName(userId);
        if ("LEFT".equals(departureReason)) {
            notificationService.createNotification(
                    rally.getOwnerId(),
                    rally.getId(),
                    NotificationType.MEMBER_LEFT,
                    "Member left " + rally.getTitle(),
                    "A member has left the rally team.",
                    Map.of("userId", userId.toString())
            );
            activityService.recordEvent(
                    rally.getId(),
                    userId,
                    "MEMBER_LEFT",
                    memberName + " left the rally",
                    Map.of("userId", userId.toString())
            );
        } else if ("REMOVED".equals(departureReason)) {
            notificationService.createNotification(
                    userId,
                    rally.getId(),
                    NotificationType.MEMBER_REMOVED,
                    "Removed from " + rally.getTitle(),
                    "You were removed from the rally team.",
                    Map.of("ownerId", rally.getOwnerId().toString())
            );
            activityService.recordEvent(
                    rally.getId(),
                    rally.getOwnerId(),
                    "MEMBER_REMOVED",
                    memberName + " was removed from the rally",
                    Map.of("userId", userId.toString())
            );
        }
    }

    private boolean isValidStatusTransition(RallyStatus current, RallyStatus target) {
        if (current == RallyStatus.ACTIVE) {
            return target == RallyStatus.COMPLETED || target == RallyStatus.CANCELLED;
        }
        if (current == RallyStatus.COMPLETED || current == RallyStatus.CANCELLED) {
            return target == RallyStatus.ARCHIVED;
        }
        return false;
    }

    private void validateDeadlines(Instant recruitmentDeadline, Instant projectDeadline) {
        if (recruitmentDeadline != null && projectDeadline != null && recruitmentDeadline.isAfter(projectDeadline)) {
            throw new BadRequestException("Recruitment deadline cannot be after project deadline");
        }
    }

    private void validateRoleSkills(List<OpenRoleRequest> roles) {
        if (roles == null || roles.isEmpty()) {
            return;
        }
        Set<Integer> allSkillIds = new LinkedHashSet<>();
        for (OpenRoleRequest role : roles) {
            if (role.requiredSkillIds() != null) {
                allSkillIds.addAll(role.requiredSkillIds());
            }
        }
        if (!allSkillIds.isEmpty()) {
            profileService.getSkillsByIds(allSkillIds);
        }
    }

    private void attachOpenRoles(Rally rally, List<OpenRoleRequest> roleRequests) {
        if (roleRequests == null || roleRequests.isEmpty()) {
            return;
        }
        for (OpenRoleRequest roleReq : roleRequests) {
            int slots = roleReq.slotsTotal() != null ? roleReq.slotsTotal() : 1;
            String desc = StringUtils.hasText(roleReq.description()) ? roleReq.description().trim() : null;
            OpenRole openRole = new OpenRole(
                    rally,
                    roleReq.title().trim(),
                    desc,
                    slots,
                    roleReq.requiredSkillIds()
            );
            rally.getOpenRoles().add(openRole);
        }
    }

    private void attachMediaItems(Rally rally, List<RallyMediaRequest> mediaRequests) {
        if (mediaRequests == null || mediaRequests.isEmpty()) {
            return;
        }
        if (mediaRequests.size() > MAX_MEDIA_ITEMS) {
            throw new BadRequestException("Cannot attach more than " + MAX_MEDIA_ITEMS + " showcase images");
        }
        for (int i = 0; i < mediaRequests.size(); i++) {
            RallyMediaRequest mediaReq = mediaRequests.get(i);
            String imageUrl = normalizeHttpImageUrl(mediaReq.imageUrl(), "Showcase image URL");
            if (imageUrl == null) {
                throw new BadRequestException("Media image URL is required");
            }
            String caption = StringUtils.hasText(mediaReq.caption()) ? mediaReq.caption().trim() : null;
            rally.getMediaItems().add(new RallyMedia(rally, imageUrl, caption, i));
        }
    }

    private boolean isRecruitmentDeadlinePassed(Rally rally) {
        return rally.getRecruitmentDeadline() != null
                && !Instant.now().isBefore(rally.getRecruitmentDeadline());
    }

    private String normalizeHttpImageUrl(String rawUrl, String label) {
        if (!StringUtils.hasText(rawUrl)) {
            return null;
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() > 2048) {
            throw new BadRequestException(label + " must not exceed 2048 characters");
        }
        try {
            URI uri = new URI(trimmed);
            String scheme = uri.getScheme();
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                throw new BadRequestException(label + " must use http:// or https://");
            }
            if (!StringUtils.hasText(uri.getHost())) {
                throw new BadRequestException(label + " must be a valid HTTP(S) URL");
            }
            return uri.toString();
        } catch (URISyntaxException ex) {
            throw new BadRequestException(label + " must be a valid HTTP(S) URL");
        }
    }

    static String normalizeGithubRepoSlug(String rawInput) {
        if (!StringUtils.hasText(rawInput)) {
            return null;
        }
        String trimmed = rawInput.trim();
        String slug;
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            try {
                URI uri = new URI(trimmed);
                String host = uri.getHost() != null ? uri.getHost().toLowerCase(java.util.Locale.ROOT) : "";
                if (!"github.com".equals(host) && !"www.github.com".equals(host)) {
                    throw new BadRequestException("Repository URL must point to github.com");
                }
                String path = uri.getPath() != null ? uri.getPath().replaceAll("^/+|/+$", "") : "";
                String[] parts = path.split("/");
                if (parts.length < 2) {
                    throw new BadRequestException("GitHub URL must include both owner and repository name");
                }
                slug = parts[0] + "/" + parts[1];
            } catch (URISyntaxException ex) {
                throw new BadRequestException("Enter a valid GitHub repository URL or owner/repo");
            }
        } else {
            slug = trimmed.replaceAll("^/+|/+$", "");
        }

        if (slug.endsWith(".git")) {
            slug = slug.substring(0, slug.length() - 4);
        }
        if (!GITHUB_SLUG_PATTERN.matcher(slug).matches()) {
            throw new BadRequestException("GitHub repository must look like https://github.com/owner/repo");
        }
        return slug;
    }
}
