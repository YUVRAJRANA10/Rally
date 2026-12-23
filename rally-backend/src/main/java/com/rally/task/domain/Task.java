package com.rally.task.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tasks")
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "rally_id", nullable = false, updatable = false)
    private UUID rallyId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private TaskStatus status = TaskStatus.TODO;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 10)
    private TaskPriority priority = TaskPriority.MEDIUM;

    @Column(name = "assignee_id")
    private UUID assigneeId;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "due_date")
    private Instant dueDate;

    @Column(name = "github_repo", length = 150)
    private String githubRepo;

    @Column(name = "github_issue_number")
    private Integer githubIssueNumber;

    @Column(name = "github_pr_number")
    private Integer githubPrNumber;

    @Column(name = "github_url", length = 500)
    private String githubUrl;

    @Column(name = "github_state", length = 20)
    private String githubState;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Task() {
    }

    public Task(
            UUID rallyId,
            String title,
            String description,
            TaskPriority priority,
            UUID assigneeId,
            UUID createdBy,
            Instant dueDate) {
        this.rallyId = rallyId;
        this.title = title;
        this.description = description;
        this.status = TaskStatus.TODO;
        this.priority = priority != null ? priority : TaskPriority.MEDIUM;
        this.assigneeId = assigneeId;
        this.createdBy = createdBy;
        this.dueDate = dueDate;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateDetails(
            String title,
            String description,
            TaskPriority priority,
            UUID assigneeId,
            Instant dueDate) {
        this.title = title;
        this.description = description;
        if (priority != null) {
            this.priority = priority;
        }
        this.assigneeId = assigneeId;
        this.dueDate = dueDate;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public void attachGitHubLink(
            String githubRepo,
            Integer githubIssueNumber,
            Integer githubPrNumber,
            String githubUrl,
            String githubState) {
        this.githubRepo = githubRepo;
        this.githubIssueNumber = githubIssueNumber;
        this.githubPrNumber = githubPrNumber;
        this.githubUrl = githubUrl;
        this.githubState = githubState;
    }

    public void setGithubState(String githubState) {
        this.githubState = githubState;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRallyId() {
        return rallyId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public TaskPriority getPriority() {
        return priority;
    }

    public UUID getAssigneeId() {
        return assigneeId;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getDueDate() {
        return dueDate;
    }

    public String getGithubRepo() {
        return githubRepo;
    }

    public Integer getGithubIssueNumber() {
        return githubIssueNumber;
    }

    public Integer getGithubPrNumber() {
        return githubPrNumber;
    }

    public String getGithubUrl() {
        return githubUrl;
    }

    public String getGithubState() {
        return githubState;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
