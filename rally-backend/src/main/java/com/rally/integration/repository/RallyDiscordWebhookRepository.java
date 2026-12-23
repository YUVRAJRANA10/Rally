package com.rally.integration.repository;

import com.rally.integration.domain.RallyDiscordWebhook;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RallyDiscordWebhookRepository extends JpaRepository<RallyDiscordWebhook, UUID> {
    void deleteByRallyId(UUID rallyId);
}
