package com.rally.task.service;

import com.rally.integration.service.DiscordWebhookService;
import com.rally.membership.service.MembershipService;
import com.rally.membership.service.RallyAuthorizationService;
import com.rally.notification.domain.NotificationType;
import com.rally.notification.service.NotificationService;
import com.rally.profile.service.ProfileService;
import com.rally.rally.service.RallyQueryService;
import com.rally.shared.exception.BadRequestException;
import com.rally.shared.exception.ConflictException;
import com.rally.shared.exception.ForbiddenException;
import com.rally.shared.exception.NotFoundException;
import com.rally.task.domain.Task;
import com.rally.task.domain.TaskPriority;
import com.rally.task.domain.TaskStatus;
import com.rally.task.dto.CreateTaskRequest;
import com.rally.task.dto.TaskResponse;
import com.rally.task.dto.TaskStatusCounts;
import com.rally.task.dto.UpdateTaskRequest;
import com.rally.task.repository.TaskRepository;
import com.rally.workspace.service.ActivityService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class TaskService {

    private final TaskRepository taskRepository;
    private final MembershipService membershipService;
    private final RallyAuthorizationService rallyAuthorizationService;
    private final ProfileService profileService;
    private final NotificationService notificationService;
    private final ActivityService activityService;
    private final RallyQueryService rallyQueryService;
    private final DiscordWebhookService discordWebhookService;

    public TaskService(
            TaskRepository taskRepository,
            MembershipService membershipService,
            RallyAuthorizationService rallyAuthorizationService,
            ProfileService profileService,
            NotificationService notificationService,
            ActivityService activityService,
            RallyQueryService rallyQueryService,
            DiscordWebhookService discordWebhookService) {
        this.taskRepository = taskRepository;
        this.membershipService = membershipService;
        this.rallyAuthorizationService = rallyAuthorizationService;
        this.profileService = profileService;
        this.notificationService = notificationService;
        this.activityService = activityService;
        this.rallyQueryService = rallyQueryService;
        this.discordWebhookService = discordWebhookService;
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> listTasks(UUID rallyId, TaskStatus statusFilter, UUID assigneeFilter) {
        List<Task> tasks;
        if (statusFilter != null && assigneeFilter != null) {
            tasks = taskRepository.findAllByRallyIdAndStatusAndAssigneeIdOrderByCreatedAtDesc(
                    rallyId, statusFilter, assigneeFilter);
        } else if (statusFilter != null) {
            tasks = taskRepository.findAllByRallyIdAndStatusOrderByCreatedAtDesc(rallyId, statusFilter);
        } else if (assigneeFilter != null) {
            tasks = taskRepository.findAllByRallyIdAndAssigneeIdOrderByCreatedAtDesc(rallyId, assigneeFilter);
        } else {
            tasks = taskRepository.findAllByRallyIdOrderByCreatedAtDesc(rallyId);
        }
        return toResponses(tasks);
    }

    @Transactional(readOnly = true)
    public TaskResponse getTask(UUID rallyId, UUID taskId) {
        Task task = findTaskOrThrow(rallyId, taskId);
        return toResponse(task);
    }

    @Transactional(readOnly = true)
    public TaskStatusCounts getStatusCounts(UUID rallyId) {
        return new TaskStatusCounts(
                taskRepository.countByRallyIdAndStatus(rallyId, TaskStatus.TODO),
                taskRepository.countByRallyIdAndStatus(rallyId, TaskStatus.IN_PROGRESS),
                taskRepository.countByRallyIdAndStatus(rallyId, TaskStatus.DONE)
        );
    }

    @Transactional
    public TaskResponse createTask(UUID rallyId, UUID creatorId, CreateTaskRequest request) {
        rallyQueryService.assertWorkspaceWritable(rallyId);
        validateActiveAssignee(rallyId, request.assigneeId());

        String title = request.title().trim();
        String description = normalizeOptional(request.description());
        Task task = new Task(
                rallyId,
                title,
                description,
                request.priority() != null ? request.priority() : TaskPriority.MEDIUM,
                request.assigneeId(),
                creatorId,
                request.dueDate()
        );
        applyGitHubMetadataIfPresent(rallyId, task, request);
        Task saved = taskRepository.saveAndFlush(task);

        String actorName = profileService.getDisplayName(creatorId);
        activityService.recordEvent(
                rallyId,
                creatorId,
                "TASK_CREATED",
                actorName + " created task \"" + saved.getTitle() + "\"",
                Map.of("taskId", saved.getId().toString(), "title", saved.getTitle())
        );

        notifyAssigneeIfNeeded(saved, creatorId);
        return toResponse(saved);
    }

    @Transactional
    public TaskResponse updateTask(UUID rallyId, UUID taskId, UUID updaterId, UpdateTaskRequest request) {
        rallyQueryService.assertWorkspaceWritable(rallyId);
        Task task = findTaskOrThrow(rallyId, taskId);
        validateActiveAssignee(rallyId, request.assigneeId());

        UUID previousAssignee = task.getAssigneeId();
        task.updateDetails(
                request.title().trim(),
                normalizeOptional(request.description()),
                request.priority(),
                request.assigneeId(),
                request.dueDate()
        );
        Task saved = taskRepository.saveAndFlush(task);

        if (!Objects.equals(previousAssignee, saved.getAssigneeId())) {
            notifyAssigneeIfNeeded(saved, updaterId);
        }
        return toResponse(saved);
    }

    @Transactional
    public TaskResponse updateTaskStatus(UUID rallyId, UUID taskId, UUID actorId, TaskStatus newStatus) {
        rallyQueryService.assertWorkspaceWritable(rallyId);
        Task task = findTaskOrThrow(rallyId, taskId);
        TaskStatus previousStatus = task.getStatus();
        task.setStatus(newStatus);
        Task saved = taskRepository.saveAndFlush(task);

        if (previousStatus != TaskStatus.DONE && newStatus == TaskStatus.DONE) {
            String actorName = profileService.getDisplayName(actorId);
            activityService.recordEvent(
                    rallyId,
                    actorId,
                    "TASK_COMPLETED",
                    actorName + " completed task \"" + saved.getTitle() + "\"",
                    Map.of("taskId", saved.getId().toString(), "title", saved.getTitle())
            );
        }

        return toResponse(saved);
    }

    @Transactional
    public void deleteTask(UUID rallyId, UUID taskId, UUID currentUserId) {
        rallyQueryService.assertWorkspaceWritable(rallyId);
        Task task = findTaskOrThrow(rallyId, taskId);
        boolean isCreator = task.getCreatedBy().equals(currentUserId);
        if (!isCreator && !rallyAuthorizationService.isOwner(rallyId, currentUserId)) {
            throw new ForbiddenException("Only the task creator or rally owner can delete this task");
        }
        taskRepository.delete(task);
    }

    private Task findTaskOrThrow(UUID rallyId, UUID taskId) {
        return taskRepository.findByIdAndRallyId(taskId, rallyId)
                .orElseThrow(() -> new NotFoundException("Task not found: " + taskId));
    }

    private void validateActiveAssignee(UUID rallyId, UUID assigneeId) {
        if (assigneeId != null && !membershipService.isActiveMember(rallyId, assigneeId)) {
            throw new BadRequestException("Task assignee must be an active member of this rally");
        }
    }

    private void applyGitHubMetadataIfPresent(UUID rallyId, Task task, CreateTaskRequest request) {
        Integer issueNumber = request.githubIssueNumber();
        Integer prNumber = request.githubPrNumber();
        String rawRepo = normalizeOptional(request.githubRepo());
        String rawUrl = normalizeOptional(request.githubUrl());
        String rawState = normalizeOptional(request.githubState());

        if (issueNumber == null && prNumber == null && rawRepo == null && rawUrl == null) {
            return;
        }
        if (issueNumber != null && prNumber != null) {
            throw new BadRequestException("A task can link to either a GitHub issue or a pull request, not both");
        }

        String repoSlug = rawRepo;
        if (repoSlug != null && repoSlug.toLowerCase(Locale.ROOT).startsWith("https://github.com/")) {
            repoSlug = repoSlug.substring("https://github.com/".length()).replaceAll("/+$", "");
        }
        if (repoSlug == null && (issueNumber != null || prNumber != null)) {
            repoSlug = rallyQueryService.getGithubRepoSlug(rallyId);
        }

        if (repoSlug != null && issueNumber != null) {
            taskRepository.findByRallyIdAndGithubRepoIgnoreCaseAndGithubIssueNumber(rallyId, repoSlug, issueNumber)
                    .ifPresent(existing -> {
                        throw new ConflictException(
                                "GitHub issue #" + issueNumber + " is already linked to task \"" + existing.getTitle() + "\"");
                    });
        }
        if (repoSlug != null && prNumber != null) {
            taskRepository.findByRallyIdAndGithubRepoIgnoreCaseAndGithubPrNumber(rallyId, repoSlug, prNumber)
                    .ifPresent(existing -> {
                        throw new ConflictException(
                                "GitHub PR #" + prNumber + " is already linked to task \"" + existing.getTitle() + "\"");
                    });
        }

        String normalizedUrl = normalizeHttpUrl(rawUrl);
        if (normalizedUrl == null && repoSlug != null) {
            if (issueNumber != null) {
                normalizedUrl = "https://github.com/" + repoSlug + "/issues/" + issueNumber;
            } else if (prNumber != null) {
                normalizedUrl = "https://github.com/" + repoSlug + "/pull/" + prNumber;
            }
        }

        String normalizedState = rawState != null
                ? rawState.toLowerCase(Locale.ROOT)
                : ((issueNumber != null || prNumber != null) ? "open" : null);

        task.attachGitHubLink(repoSlug, issueNumber, prNumber, normalizedUrl, normalizedState);
    }

    private String normalizeHttpUrl(String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            return null;
        }
        String trimmed = rawUrl.trim();
        try {
            URI uri = new URI(trimmed);
            String scheme = uri.getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
                throw new BadRequestException("GitHub link URL must start with http:// or https://");
            }
            if (!StringUtils.hasText(uri.getHost())) {
                throw new BadRequestException("Invalid GitHub link URL");
            }
            return trimmed;
        } catch (URISyntaxException ex) {
            throw new BadRequestException("Invalid GitHub link URL");
        }
    }

    private void notifyAssigneeIfNeeded(Task saved, UUID actorId) {
        UUID assigneeId = saved.getAssigneeId();
        if (assigneeId == null) {
            return;
        }
        if (!assigneeId.equals(actorId)) {
            notificationService.createNotification(
                    assigneeId,
                    saved.getRallyId(),
                    NotificationType.TASK_ASSIGNED,
                    "Assigned to task: " + saved.getTitle(),
                    "You were assigned a task in your rally workspace.",
                    Map.of("taskId", saved.getId().toString(), "assignedBy", actorId.toString())
            );
        }
        String assigneeName = profileService.getDisplayName(assigneeId);
        String rallyTitle = rallyQueryService.getRallyTitlesByIds(Set.of(saved.getRallyId()))
                .getOrDefault(saved.getRallyId(), "Rally Workspace");
        discordWebhookService.notifyTaskAssigned(
                saved.getRallyId(),
                rallyTitle,
                saved.getTitle(),
                saved.getPriority().name(),
                assigneeName,
                saved.getGithubUrl()
        );
    }

    private String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private TaskResponse toResponse(Task task) {
        return toResponses(List.of(task)).get(0);
    }

    private List<TaskResponse> toResponses(List<Task> tasks) {
        if (tasks.isEmpty()) {
            return List.of();
        }
        Set<UUID> userIds = new HashSet<>();
        for (Task task : tasks) {
            userIds.add(task.getCreatedBy());
            if (task.getAssigneeId() != null) {
                userIds.add(task.getAssigneeId());
            }
        }
        var identities = profileService.getIdentitySummariesByUserIds(userIds);

        return tasks.stream()
                .map(t -> {
                    var assignee = t.getAssigneeId() != null ? identities.get(t.getAssigneeId()) : null;
                    var creator = identities.get(t.getCreatedBy());
                    return new TaskResponse(
                            t.getId(),
                            t.getRallyId(),
                            t.getTitle(),
                            t.getDescription(),
                            t.getStatus(),
                            t.getPriority(),
                            t.getAssigneeId(),
                            t.getAssigneeId() != null ? (assignee != null ? assignee.displayName() : "Unknown") : null,
                            t.getAssigneeId() != null && assignee != null ? assignee.username() : null,
                            t.getAssigneeId() != null && assignee != null ? assignee.avatarUrl() : null,
                            t.getCreatedBy(),
                            creator != null ? creator.displayName() : "Unknown",
                            creator != null ? creator.username() : null,
                            creator != null ? creator.avatarUrl() : null,
                            t.getDueDate(),
                            t.getGithubRepo(),
                            t.getGithubIssueNumber(),
                            t.getGithubPrNumber(),
                            t.getGithubUrl(),
                            t.getGithubState(),
                            t.getCreatedAt(),
                            t.getUpdatedAt()
                    );
                })
                .toList();
    }
}
