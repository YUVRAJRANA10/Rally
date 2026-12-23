package com.rally.auth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.shared.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class HttpResendEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(HttpResendEmailSender.class);
    private static final URI RESEND_EMAILS_URI = URI.create("https://api.resend.com/emails");
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(8);

    private final MailConfigProperties config;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public HttpResendEmailSender(MailConfigProperties config, ObjectMapper objectMapper) {
        this.config = config;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public boolean isConfigured() {
        return config.isConfigured();
    }

    @Override
    public void sendEmail(String toEmail, String subject, String textBody, String htmlBody) {
        sendEmail(toEmail, subject, textBody, htmlBody, List.of());
    }

    @Override
    public void sendEmail(
            String toEmail,
            String subject,
            String textBody,
            String htmlBody,
            List<EmailAttachment> attachments) {
        if (!config.isConfigured()) {
            log.debug("Email delivery unconfigured (set RESEND_API_KEY). Dev preview -> to={}, subject={}\n{}",
                    toEmail, subject, textBody);
            return;
        }

        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("from", config.getFromAddress());
            payload.put("to", List.of(toEmail));
            payload.put("subject", subject);
            payload.put("text", textBody);
            payload.put("html", htmlBody);
            if (attachments != null && !attachments.isEmpty()) {
                List<Map<String, String>> attachmentList = attachments.stream()
                        .map(att -> Map.of(
                                "filename", att.filename(),
                                "content", att.base64Content()
                        ))
                        .toList();
                payload.put("attachments", attachmentList);
            }

            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder(RESEND_EMAILS_URI)
                    .timeout(REQUEST_TIMEOUT)
                    .header("Authorization", "Bearer " + config.getResendApiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Resend API returned status {}: {}", response.statusCode(), response.body());
                throw new ServiceUnavailableException(
                        "Email delivery service rejected the request right now",
                        "EMAIL_DELIVERY_FAILED"
                );
            }
        } catch (ServiceUnavailableException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("Interrupted while sending email", "EMAIL_DELIVERY_FAILED");
        } catch (Exception ex) {
            log.warn("Failed to deliver email via Resend: {}", ex.getMessage());
            throw new ServiceUnavailableException("Unable to deliver email right now", "EMAIL_DELIVERY_FAILED");
        }
    }
}
