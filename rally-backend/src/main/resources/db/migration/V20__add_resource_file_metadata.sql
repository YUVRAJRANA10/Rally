-- ============================================================
-- V20: Add Private File Storage Metadata to Resources Table
-- ============================================================

ALTER TABLE resources
    ADD COLUMN IF NOT EXISTS storage_provider VARCHAR(30),
    ADD COLUMN IF NOT EXISTS storage_public_id VARCHAR(512),
    ADD COLUMN IF NOT EXISTS storage_resource_type VARCHAR(20),
    ADD COLUMN IF NOT EXISTS storage_delivery_type VARCHAR(20),
    ADD COLUMN IF NOT EXISTS original_filename VARCHAR(255),
    ADD COLUMN IF NOT EXISTS file_size_bytes BIGINT;
