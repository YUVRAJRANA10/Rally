package com.rally.rally.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "rallies")
public class Rally {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "title", nullable = false, length = 120)
    private String title;

    @Column(name = "description", nullable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private RallyCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RallyStatus status = RallyStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(name = "recruitment_status", nullable = false, length = 10)
    private RecruitmentStatus recruitmentStatus = RecruitmentStatus.OPEN;

    @Column(name = "max_members", nullable = false)
    private int maxMembers;

    @Column(name = "current_member_count", nullable = false)
    private int currentMemberCount = 1;

    @Column(name = "recruitment_deadline")
    private Instant recruitmentDeadline;

    @Column(name = "project_deadline")
    private Instant projectDeadline;

    @Column(name = "is_public", nullable = false)
    private boolean isPublic = true;

    @Column(name = "logo_url", length = 2048)
    private String logoUrl;

    @Column(name = "github_repo", length = 200)
    private String githubRepo;

    @OneToMany(mappedBy = "rally", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    @BatchSize(size = 25)
    private List<OpenRole> openRoles = new ArrayList<>();

    @OneToMany(mappedBy = "rally", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    @BatchSize(size = 25)
    private List<RallyMedia> mediaItems = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Rally() {
    }

    public Rally(
            UUID ownerId,
            String title,
            String description,
            RallyCategory category,
            int maxMembers,
            Instant recruitmentDeadline,
            Instant projectDeadline,
            boolean isPublic) {
        this.ownerId = ownerId;
        this.title = title;
        this.description = description;
        this.category = category;
        this.status = RallyStatus.ACTIVE;
        this.recruitmentStatus = RecruitmentStatus.OPEN;
        this.maxMembers = maxMembers;
        this.currentMemberCount = 1;
        this.recruitmentDeadline = recruitmentDeadline;
        this.projectDeadline = projectDeadline;
        this.isPublic = isPublic;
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

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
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

    public RallyCategory getCategory() {
        return category;
    }

    public void setCategory(RallyCategory category) {
        this.category = category;
    }

    public RallyStatus getStatus() {
        return status;
    }

    public void setStatus(RallyStatus status) {
        this.status = status;
    }

    public RecruitmentStatus getRecruitmentStatus() {
        return recruitmentStatus;
    }

    public void setRecruitmentStatus(RecruitmentStatus recruitmentStatus) {
        this.recruitmentStatus = recruitmentStatus;
    }

    public int getMaxMembers() {
        return maxMembers;
    }

    public void setMaxMembers(int maxMembers) {
        this.maxMembers = maxMembers;
    }

    public int getCurrentMemberCount() {
        return currentMemberCount;
    }

    public void setCurrentMemberCount(int currentMemberCount) {
        this.currentMemberCount = currentMemberCount;
    }

    public Instant getRecruitmentDeadline() {
        return recruitmentDeadline;
    }

    public void setRecruitmentDeadline(Instant recruitmentDeadline) {
        this.recruitmentDeadline = recruitmentDeadline;
    }

    public Instant getProjectDeadline() {
        return projectDeadline;
    }

    public void setProjectDeadline(Instant projectDeadline) {
        this.projectDeadline = projectDeadline;
    }

    public boolean isPublic() {
        return isPublic;
    }

    public void setPublic(boolean isPublic) {
        this.isPublic = isPublic;
    }

    public List<OpenRole> getOpenRoles() {
        return openRoles;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
    }

    public String getGithubRepo() {
        return githubRepo;
    }

    public void setGithubRepo(String githubRepo) {
        this.githubRepo = githubRepo;
    }

    public List<RallyMedia> getMediaItems() {
        return mediaItems;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
