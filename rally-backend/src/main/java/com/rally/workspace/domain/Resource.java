package com.rally.workspace.domain;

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
@Table(name = "resources")
public class Resource {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "rally_id", nullable = false, updatable = false)
    private UUID rallyId;

    @Column(name = "added_by", nullable = false, updatable = false)
    private UUID addedBy;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "url", nullable = false, length = 2048)
    private String url;

    @Column(name = "description")
    private String description;

    @Column(name = "storage_provider", length = 30)
    private String storageProvider;

    @Column(name = "storage_public_id", length = 512)
    private String storagePublicId;

    @Column(name = "storage_resource_type", length = 20)
    private String storageResourceType;

    @Column(name = "storage_delivery_type", length = 20)
    private String storageDeliveryType;

    @Column(name = "original_filename", length = 255)
    private String originalFilename;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Resource() {
    }

    public Resource(UUID rallyId, UUID addedBy, String title, String url, String description) {
        this.rallyId = rallyId;
        this.addedBy = addedBy;
        this.title = title;
        this.url = url;
        this.description = description;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getRallyId() {
        return rallyId;
    }

    public UUID getAddedBy() {
        return addedBy;
    }

    public String getTitle() {
        return title;
    }

    public String getUrl() {
        return url;
    }

    public String getDescription() {
        return description;
    }

    public String getStorageProvider() {
        return storageProvider;
    }

    public String getStoragePublicId() {
        return storagePublicId;
    }

    public String getStorageResourceType() {
        return storageResourceType;
    }

    public String getStorageDeliveryType() {
        return storageDeliveryType;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public Long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void attachStoredFile(
            String storageProvider,
            String storagePublicId,
            String storageResourceType,
            String storageDeliveryType,
            String originalFilename,
            Long fileSizeBytes) {
        this.storageProvider = storageProvider;
        this.storagePublicId = storagePublicId;
        this.storageResourceType = storageResourceType;
        this.storageDeliveryType = storageDeliveryType;
        this.originalFilename = originalFilename;
        this.fileSizeBytes = fileSizeBytes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
