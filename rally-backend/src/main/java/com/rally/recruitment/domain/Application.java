package com.rally.recruitment.domain;

import com.rally.shared.exception.ConflictException;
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
@Table(name = "applications")
public class Application {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "rally_id", nullable = false, updatable = false)
    private UUID rallyId;

    @Column(name = "applicant_id", nullable = false, updatable = false)
    private UUID applicantId;

    @Column(name = "open_role_id")
    private UUID openRoleId;

    @Column(name = "message")
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private ApplicationStatus status = ApplicationStatus.PENDING;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Application() {
    }

    public Application(UUID rallyId, UUID applicantId, UUID openRoleId, String message) {
        this.rallyId = rallyId;
        this.applicantId = applicantId;
        this.openRoleId = openRoleId;
        this.message = message;
        this.status = ApplicationStatus.PENDING;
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

    public void accept(UUID reviewerId, Instant now) {
        if (this.status != ApplicationStatus.PENDING) {
            throw new ConflictException("Only pending applications can be accepted");
        }
        this.status = ApplicationStatus.ACCEPTED;
        this.reviewedBy = reviewerId;
        this.reviewedAt = now;
    }

    public void reject(UUID reviewerId, Instant now) {
        if (this.status != ApplicationStatus.PENDING) {
            throw new ConflictException("Only pending applications can be rejected");
        }
        this.status = ApplicationStatus.REJECTED;
        this.reviewedBy = reviewerId;
        this.reviewedAt = now;
    }

    public void withdraw() {
        if (this.status != ApplicationStatus.PENDING) {
            throw new ConflictException("Only pending applications can be withdrawn");
        }
        this.status = ApplicationStatus.WITHDRAWN;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRallyId() {
        return rallyId;
    }

    public UUID getApplicantId() {
        return applicantId;
    }

    public UUID getOpenRoleId() {
        return openRoleId;
    }

    public String getMessage() {
        return message;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public UUID getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
