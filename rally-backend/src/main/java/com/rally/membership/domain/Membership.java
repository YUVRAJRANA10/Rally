package com.rally.membership.domain;

import com.rally.shared.exception.ConflictException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "memberships")
public class Membership {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "rally_id", nullable = false, updatable = false)
    private UUID rallyId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 10)
    private MemberRole role = MemberRole.MEMBER;

    @Column(name = "open_role_id")
    private UUID openRoleId;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    @Column(name = "left_at")
    private Instant leftAt;

    @Column(name = "departure_reason", length = 20)
    private String departureReason;

    @Column(name = "last_read_at")
    private Instant lastReadAt;

    protected Membership() {
    }

    public Membership(UUID rallyId, UUID userId, MemberRole role, UUID openRoleId) {
        this.rallyId = rallyId;
        this.userId = userId;
        this.role = role;
        this.openRoleId = openRoleId;
    }

    @PrePersist
    protected void onCreate() {
        if (this.joinedAt == null) {
            this.joinedAt = Instant.now();
        }
    }

    public boolean isActive() {
        return leftAt == null;
    }

    public void markDeparted(Instant now, String reason) {
        if (this.leftAt != null) {
            throw new ConflictException("Membership is already inactive");
        }
        this.leftAt = now;
        this.departureReason = reason;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRallyId() {
        return rallyId;
    }

    public UUID getUserId() {
        return userId;
    }

    public MemberRole getRole() {
        return role;
    }

    public void setRole(MemberRole role) {
        this.role = role;
    }

    public UUID getOpenRoleId() {
        return openRoleId;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public Instant getLeftAt() {
        return leftAt;
    }

    public String getDepartureReason() {
        return departureReason;
    }

    public Instant getLastReadAt() {
        return lastReadAt;
    }

    public void updateLastReadAt(Instant lastReadAt) {
        this.lastReadAt = lastReadAt;
    }
}
