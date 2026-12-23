package com.rally.integration.service;

public interface DiscordWebhookHttpClient {
    void postJson(String webhookUrl, String jsonPayload);
}
