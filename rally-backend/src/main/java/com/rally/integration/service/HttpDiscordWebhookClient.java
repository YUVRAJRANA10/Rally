package com.rally.integration.service;

import com.rally.shared.exception.BadRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Component
public class HttpDiscordWebhookClient implements DiscordWebhookHttpClient {

    private static final Logger log = LoggerFactory.getLogger(HttpDiscordWebhookClient.class);

    private final HttpClient httpClient;

    public HttpDiscordWebhookClient() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public void postJson(String webhookUrl, String jsonPayload) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(webhookUrl))
                .timeout(Duration.ofSeconds(6))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("User-Agent", "Rally-Workspace-Webhook/1.0")
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return;
            }
            if (status == 401 || status == 403 || status == 404) {
                throw new BadRequestException("Discord rejected this webhook URL (HTTP " + status + "). Verify it was not deleted.");
            }
            if (status == 429) {
                throw new BadRequestException("Discord rate limited webhook deliveries right now. Please try again shortly.");
            }
            throw new BadRequestException("Discord webhook delivery failed with status HTTP " + status + ".");
        } catch (BadRequestException ex) {
            throw ex;
        } catch (IOException ex) {
            log.warn("Discord webhook network failure: {}", ex.getMessage());
            throw new BadRequestException("Could not reach Discord webhook endpoint.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Interrupted while sending Discord webhook");
            throw new BadRequestException("Interrupted while contacting Discord.");
        }
    }
}
