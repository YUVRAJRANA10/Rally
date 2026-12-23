package com.rally.recruitment.domain;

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
@Table(name = "rally_invite_links")
public class RallyInviteLink {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "rally_id", nullable = false, updatable = false)
    private UUID rallyId;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "token", nullable = false, unique = true, length = 64)
    private String token;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected RallyInviteLink() {
    }

    public RallyInviteLink(UUID rallyId, UUID createdBy, String token) {
        this.rallyId = rallyId;
        this.createdBy = createdBy;
        this.token = token;
        this.active = true;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public void revoke(Instant now) {
        this.active = false;
        this.revokedAt = now;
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

    public String getToken() {
        return token;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
