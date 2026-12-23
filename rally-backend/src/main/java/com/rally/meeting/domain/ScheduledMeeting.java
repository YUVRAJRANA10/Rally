package com.rally.meeting.domain;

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
@Table(name = "scheduled_meetings")
public class ScheduledMeeting {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "rally_id", nullable = false, updatable = false)
    private UUID rallyId;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(nullable = false, length = 140)
    private String title;

    @Column(length = 1000)
    private String notes;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes = 30;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ScheduledMeetingStatus status = ScheduledMeetingStatus.SCHEDULED;

    @Column(name = "started_meeting_id")
    private UUID startedMeetingId;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ScheduledMeeting() {
    }

    public ScheduledMeeting(
            UUID rallyId,
            UUID createdBy,
            String title,
            String notes,
            Instant scheduledAt,
            int durationMinutes) {
        this.rallyId = rallyId;
        this.createdBy = createdBy;
        this.title = title;
        this.notes = notes;
        this.scheduledAt = scheduledAt;
        this.durationMinutes = durationMinutes;
        this.status = ScheduledMeetingStatus.SCHEDULED;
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

    public void markStarted(UUID meetingId) {
        this.status = ScheduledMeetingStatus.STARTED;
        this.startedMeetingId = meetingId;
    }

    public void markCancelled() {
        this.status = ScheduledMeetingStatus.CANCELLED;
        this.cancelledAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getRallyId() {
        return rallyId;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public String getTitle() {
        return title;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public ScheduledMeetingStatus getStatus() {
        return status;
    }

    public UUID getStartedMeetingId() {
        return startedMeetingId;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
