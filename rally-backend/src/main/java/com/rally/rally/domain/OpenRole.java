package com.rally.rally.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "open_roles")
public class OpenRole {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rally_id", nullable = false)
    private Rally rally;

    @Column(name = "title", nullable = false, length = 80)
    private String title;

    @Column(name = "description")
    private String description;

    @Column(name = "slots_total", nullable = false)
    private int slotsTotal = 1;

    @Column(name = "slots_filled", nullable = false)
    private int slotsFilled = 0;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "role_skills", joinColumns = @JoinColumn(name = "role_id"))
    @Column(name = "skill_id")
    @BatchSize(size = 50)
    private Set<Integer> requiredSkillIds = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OpenRole() {
    }

    public OpenRole(Rally rally, String title, String description, int slotsTotal, Set<Integer> requiredSkillIds) {
        this.rally = rally;
        this.title = title;
        this.description = description;
        this.slotsTotal = slotsTotal;
        this.slotsFilled = 0;
        if (requiredSkillIds != null) {
            this.requiredSkillIds.addAll(requiredSkillIds);
        }
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }

    public int getSlotsAvailable() {
        return Math.max(0, slotsTotal - slotsFilled);
    }

    public boolean isFilled() {
        return slotsFilled >= slotsTotal;
    }

    public void incrementSlotsFilled() {
        this.slotsFilled += 1;
    }

    public void decrementSlotsFilled() {
        if (this.slotsFilled > 0) {
            this.slotsFilled -= 1;
        }
    }

    public UUID getId() {
        return id;
    }

    public Rally getRally() {
        return rally;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getSlotsTotal() {
        return slotsTotal;
    }

    public void setSlotsTotal(int slotsTotal) {
        this.slotsTotal = slotsTotal;
    }

    public int getSlotsFilled() {
        return slotsFilled;
    }

    public Set<Integer> getRequiredSkillIds() {
        return requiredSkillIds;
    }

    public void setRequiredSkillIds(Set<Integer> requiredSkillIds) {
        this.requiredSkillIds.clear();
        if (requiredSkillIds != null) {
            this.requiredSkillIds.addAll(requiredSkillIds);
        }
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
