package com.rally.integration.controller;

import com.rally.auth.dto.MessageResponse;
import com.rally.integration.dto.DiscordStatusResponse;
import com.rally.integration.dto.DiscordWebhookResponse;
import com.rally.integration.dto.UpsertDiscordWebhookRequest;
import com.rally.integration.service.DiscordWebhookService;
import com.rally.shared.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rallies/{rallyId}/integrations/discord")
@Tag(name = "Integrations", description = "Owner-managed Discord webhook notifications for a Rally workspace")
public class DiscordWebhookController {

    private final DiscordWebhookService discordWebhookService;

    public DiscordWebhookController(DiscordWebhookService discordWebhookService) {
        this.discordWebhookService = discordWebhookService;
    }

    @GetMapping
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Get Discord webhook configuration (masked URL) for a rally (owner only)")
    public ResponseEntity<DiscordWebhookResponse> getDiscordWebhook(@PathVariable UUID rallyId) {
        return ResponseEntity.ok(discordWebhookService.getConfig(rallyId));
    }

    @GetMapping("/status")
    @PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
    @Operation(summary = "Check whether Discord channel notifications are active for this workspace (members)")
    public ResponseEntity<DiscordStatusResponse> getDiscordStatus(@PathVariable UUID rallyId) {
        return ResponseEntity.ok(discordWebhookService.getMemberStatus(rallyId));
    }

    @PutMapping
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Save or update Discord webhook URL and event notification toggles (owner only)")
    public ResponseEntity<DiscordWebhookResponse> upsertDiscordWebhook(
            @PathVariable UUID rallyId,
            @Valid @RequestBody UpsertDiscordWebhookRequest request) {
        UUID ownerId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(discordWebhookService.upsertConfig(rallyId, ownerId, request));
    }

    @PostMapping("/test")
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Send a test ping message to the saved Discord webhook (owner only)")
    public ResponseEntity<MessageResponse> testDiscordWebhook(@PathVariable UUID rallyId) {
        discordWebhookService.sendTestMessage(rallyId);
        return ResponseEntity.ok(new MessageResponse("Test ping sent to your Discord channel."));
    }

    @DeleteMapping
    @PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal)")
    @Operation(summary = "Disconnect and remove the Discord webhook for a rally (owner only)")
    public ResponseEntity<Void> deleteDiscordWebhook(@PathVariable UUID rallyId) {
        discordWebhookService.deleteConfig(rallyId);
        return ResponseEntity.noContent().build();
    }
}
