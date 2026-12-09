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
@Table(name = "invitations")
public class Invitation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "rally_id", nullable = false, updatable = false)
    private UUID rallyId;

    @Column(name = "invitee_id", nullable = false, updatable = false)
    private UUID inviteeId;

    @Column(name = "invited_by", nullable = false, updatable = false)
    private UUID invitedBy;

    @Column(name = "open_role_id")
    private UUID openRoleId;

    @Column(name = "message")
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private InvitationStatus status = InvitationStatus.PENDING;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Invitation() {
    }

    public Invitation(
            UUID rallyId,
            UUID inviteeId,
            UUID invitedBy,
            UUID openRoleId,
            String message,
            Instant expiresAt) {
        this.rallyId = rallyId;
        this.inviteeId = inviteeId;
        this.invitedBy = invitedBy;
        this.openRoleId = openRoleId;
        this.message = message;
        this.status = InvitationStatus.PENDING;
        this.expiresAt = expiresAt;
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

    public boolean isExpired(Instant now) {
        return this.expiresAt != null && !this.expiresAt.isAfter(now);
    }

    public void accept(Instant now) {
        ensurePendingAndNotExpired(now, "accepted");
        this.status = InvitationStatus.ACCEPTED;
    }

    public void decline(Instant now) {
        ensurePendingAndNotExpired(now, "declined");
        this.status = InvitationStatus.DECLINED;
    }

    public void cancel() {
        if (this.status != InvitationStatus.PENDING) {
            throw new ConflictException("Only pending invitations can be cancelled");
        }
        this.status = InvitationStatus.CANCELLED;
    }

    public void markExpired() {
        if (this.status == InvitationStatus.PENDING) {
            this.status = InvitationStatus.EXPIRED;
        }
    }

    private void ensurePendingAndNotExpired(Instant now, String action) {
        if (this.status != InvitationStatus.PENDING) {
            throw new ConflictException("Only pending invitations can be " + action);
        }
        if (isExpired(now)) {
            throw new ConflictException("Invitation has expired");
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getRallyId() {
        return rallyId;
    }

    public UUID getInviteeId() {
        return inviteeId;
    }

    public UUID getInvitedBy() {
        return invitedBy;
    }

    public UUID getOpenRoleId() {
        return openRoleId;
    }

    public String getMessage() {
        return message;
    }

    public InvitationStatus getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
