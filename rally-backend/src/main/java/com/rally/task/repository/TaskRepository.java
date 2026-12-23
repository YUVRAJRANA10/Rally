package com.rally.task.repository;

import com.rally.task.domain.Task;
import com.rally.task.domain.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaskRepository extends JpaRepository<Task, UUID> {

    Optional<Task> findByIdAndRallyId(UUID id, UUID rallyId);

    List<Task> findAllByRallyIdOrderByCreatedAtDesc(UUID rallyId);

    List<Task> findAllByRallyIdAndStatusOrderByCreatedAtDesc(UUID rallyId, TaskStatus status);

    List<Task> findAllByRallyIdAndAssigneeIdOrderByCreatedAtDesc(UUID rallyId, UUID assigneeId);

    List<Task> findAllByRallyIdAndStatusAndAssigneeIdOrderByCreatedAtDesc(
            UUID rallyId,
            TaskStatus status,
            UUID assigneeId);

    long countByRallyIdAndStatus(UUID rallyId, TaskStatus status);

    Optional<Task> findByRallyIdAndGithubRepoIgnoreCaseAndGithubIssueNumber(
            UUID rallyId,
            String githubRepo,
            Integer githubIssueNumber);

    Optional<Task> findByRallyIdAndGithubRepoIgnoreCaseAndGithubPrNumber(
            UUID rallyId,
            String githubRepo,
            Integer githubPrNumber);

    List<Task> findAllByRallyIdAndGithubRepoIgnoreCase(UUID rallyId, String githubRepo);
}
