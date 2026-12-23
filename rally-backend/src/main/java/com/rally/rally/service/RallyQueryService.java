package com.rally.rally.service;

import com.rally.membership.dto.MemberResponse;
import com.rally.membership.service.MembershipService;
import com.rally.rally.domain.OpenRole;
import com.rally.rally.domain.Rally;
import com.rally.rally.domain.RallyCategory;
import com.rally.rally.domain.RallyStatus;
import com.rally.rally.domain.RecruitmentStatus;
import com.rally.rally.dto.RallyResponse;
import com.rally.rally.dto.RallySummaryResponse;
import com.rally.rally.repository.OpenRoleRepository;
import com.rally.rally.repository.RallyRepository;
import com.rally.rally.repository.RallySpecifications;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import com.rally.shared.pagination.PagedResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RallyQueryService {

    private static final int MAX_PAGE_SIZE = 50;

    private final RallyRepository rallyRepository;
    private final OpenRoleRepository openRoleRepository;
    private final MembershipService membershipService;
    private final RallyMapper rallyMapper;

    public RallyQueryService(
            RallyRepository rallyRepository,
            OpenRoleRepository openRoleRepository,
            MembershipService membershipService,
            RallyMapper rallyMapper) {
        this.rallyRepository = rallyRepository;
        this.openRoleRepository = openRoleRepository;
        this.membershipService = membershipService;
        this.rallyMapper = rallyMapper;
    }

    @Transactional(readOnly = true)
    public PagedResponse<RallySummaryResponse> discover(
            String search,
            RallyCategory category,
            RallyStatus status,
            RecruitmentStatus recruitmentStatus,
            List<Integer> skillIds,
            int page,
            int size,
            String sortBy) {

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Sort sort = resolveSort(sortBy);
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        Specification<Rally> spec = RallySpecifications.publicDiscovery(
                search, category, status, recruitmentStatus, skillIds);

        Page<Rally> rallyPage = rallyRepository.findAll(spec, pageable);
        List<RallySummaryResponse> summaries = rallyMapper.toSummaryResponses(rallyPage.getContent());

        return new PagedResponse<>(
                summaries,
                rallyPage.getNumber(),
                rallyPage.getSize(),
                rallyPage.getTotalElements(),
                rallyPage.getTotalPages(),
                rallyPage.isLast()
        );
    }

    @Transactional(readOnly = true)
    public RallyResponse getRally(UUID rallyId, UUID currentUserId) {
        Rally rally = rallyRepository.findById(rallyId)
                .orElseThrow(() -> new NotFoundException("Rally not found: " + rallyId));

        boolean isMember = currentUserId != null && membershipService.isActiveMember(rallyId, currentUserId);
        if (!rally.isPublic() && !isMember) {
            if (currentUserId == null) {
                throw new InsufficientAuthenticationException("Authentication is required to view this rally");
            }
            throw new ForbiddenException("You do not have access to this private rally");
        }

        List<MemberResponse> members = isMember ? membershipService.getActiveMembers(rallyId) : null;
        return rallyMapper.toDetailResponse(rally, currentUserId, members);
    }

    @Transactional(readOnly = true)
    public RallyResponse getRallyForInviteLink(UUID rallyId, UUID currentUserId) {
        Rally rally = rallyRepository.findById(rallyId)
                .orElseThrow(() -> new NotFoundException("Rally not found: " + rallyId));
        boolean isMember = currentUserId != null && membershipService.isActiveMember(rallyId, currentUserId);
        List<MemberResponse> members = isMember ? membershipService.getActiveMembers(rallyId) : null;
        return rallyMapper.toDetailResponse(rally, currentUserId, members);
    }

    @Transactional(readOnly = true)
    public List<RallySummaryResponse> getMyRallies(UUID userId) {
        List<UUID> rallyIds = membershipService.getActiveRallyIdsForUser(userId);
        if (rallyIds.isEmpty()) {
            return List.of();
        }

        Map<UUID, Rally> ralliesById = rallyRepository.findAllById(rallyIds).stream()
                .collect(Collectors.toMap(Rally::getId, Function.identity()));

        List<Rally> orderedRallies = rallyIds.stream()
                .map(ralliesById::get)
                .filter(java.util.Objects::nonNull)
                .toList();

        return rallyMapper.toSummaryResponses(orderedRallies);
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> getRallyTitlesByIds(Collection<UUID> rallyIds) {
        if (rallyIds == null || rallyIds.isEmpty()) {
            return Map.of();
        }
        return rallyRepository.findAllById(rallyIds).stream()
                .collect(Collectors.toMap(Rally::getId, Rally::getTitle));
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> getOpenRoleTitlesByIds(Collection<UUID> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return Map.of();
        }
        return openRoleRepository.findAllByIdIn(roleIds).stream()
                .collect(Collectors.toMap(OpenRole::getId, OpenRole::getTitle));
    }

    @Transactional(readOnly = true)
    public void assertWorkspaceWritable(UUID rallyId) {
        RallyStatus status = rallyRepository.findStatusById(rallyId)
                .orElseThrow(() -> new NotFoundException("Rally not found: " + rallyId));
        if (status == RallyStatus.CANCELLED || status == RallyStatus.ARCHIVED) {
            throw new ConflictException("Workspace is read-only because this rally is " + status);
        }
    }

    @Transactional(readOnly = true)
    public String getGithubRepoSlug(UUID rallyId) {
        return rallyRepository.findGithubRepoById(rallyId).orElse(null);
    }

    private Sort resolveSort(String sortBy) {
        if ("deadline".equalsIgnoreCase(sortBy)) {
            return Sort.by(Sort.Order.asc("recruitmentDeadline").nullsLast(), Sort.Order.desc("createdAt"));
        }
        return Sort.by(Sort.Direction.DESC, "createdAt");
    }
}
