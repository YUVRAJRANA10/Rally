package com.rally.meeting.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "meetings")
public class Meeting {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "rally_id", nullable = false, updatable = false)
    private UUID rallyId;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "ended_by")
    private UUID endedBy;

    @Column(name = "livekit_room", nullable = false, unique = true, length = 120, updatable = false)
    private String livekitRoom;

    @Column(name = "title", length = 120)
    private String title;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "empty_since")
    private Instant emptySince;

    protected Meeting() {
    }

    public Meeting(UUID rallyId, UUID createdBy, String livekitRoom, String title) {
        this.rallyId = rallyId;
        this.createdBy = createdBy;
        this.livekitRoom = livekitRoom;
        this.title = title;
        this.active = true;
    }

    @PrePersist
    protected void onCreate() {
        if (this.startedAt == null) {
            this.startedAt = Instant.now();
        }
        if (this.active && this.emptySince == null) {
            this.emptySince = this.startedAt;
        }
    }

    public void end(UUID endedByUserId, Instant endedAt) {
        this.active = false;
        this.endedBy = endedByUserId;
        this.endedAt = endedAt != null ? endedAt : Instant.now();
        this.emptySince = null;
    }

    public void markEmptyIfUnset(Instant timestamp) {
        if (this.active && this.emptySince == null) {
            this.emptySince = timestamp != null ? timestamp : Instant.now();
        }
    }

    public void clearEmptySince() {
        this.emptySince = null;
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

    public UUID getEndedBy() {
        return endedBy;
    }

    public String getLivekitRoom() {
        return livekitRoom;
    }

    public String getTitle() {
        return title;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getEmptySince() {
        return emptySince;
    }
}
