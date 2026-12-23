package com.rally.integration.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rally_discord_webhooks")
public class RallyDiscordWebhook {

    @Id
    @Column(name = "rally_id", nullable = false, updatable = false)
    private UUID rallyId;

    @Column(name = "webhook_url", nullable = false, length = 500)
    private String webhookUrl;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "notify_applications", nullable = false)
    private boolean notifyApplications = true;

    @Column(name = "notify_members", nullable = false)
    private boolean notifyMembers = true;

    @Column(name = "notify_tasks", nullable = false)
    private boolean notifyTasks = true;

    @Column(name = "notify_meetings", nullable = false)
    private boolean notifyMeetings = true;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RallyDiscordWebhook() {
    }

    public RallyDiscordWebhook(
            UUID rallyId,
            String webhookUrl,
            boolean enabled,
            boolean notifyApplications,
            boolean notifyMembers,
            boolean notifyTasks,
            boolean notifyMeetings,
            UUID updatedBy) {
        this.rallyId = rallyId;
        this.webhookUrl = webhookUrl;
        this.enabled = enabled;
        this.notifyApplications = notifyApplications;
        this.notifyMembers = notifyMembers;
        this.notifyTasks = notifyTasks;
        this.notifyMeetings = notifyMeetings;
        this.updatedBy = updatedBy;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateConfig(
            String webhookUrl,
            boolean enabled,
            boolean notifyApplications,
            boolean notifyMembers,
            boolean notifyTasks,
            boolean notifyMeetings,
            UUID updatedBy) {
        this.webhookUrl = webhookUrl;
        this.enabled = enabled;
        this.notifyApplications = notifyApplications;
        this.notifyMembers = notifyMembers;
        this.notifyTasks = notifyTasks;
        this.notifyMeetings = notifyMeetings;
        this.updatedBy = updatedBy;
    }

    public UUID getRallyId() {
        return rallyId;
    }

    public String getWebhookUrl() {
        return webhookUrl;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isNotifyApplications() {
        return notifyApplications;
    }

    public boolean isNotifyMembers() {
        return notifyMembers;
    }

    public boolean isNotifyTasks() {
        return notifyTasks;
    }

    public boolean isNotifyMeetings() {
        return notifyMeetings;
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
