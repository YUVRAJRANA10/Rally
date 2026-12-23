package com.rally.roadmap;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rally.auth.service.MailConfigProperties;
import com.rally.integration.repository.RallyDiscordWebhookRepository;
import com.rally.integration.service.DiscordWebhookHttpClient;
import com.rally.integration.service.DiscordWebhookService;
import com.rally.meeting.service.CalendarIcsBuilder;
import com.rally.rally.service.RallyQueryService;
import com.rally.shared.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CalendarAndDiscordUnitTest {

    @Test
    @DisplayName("Discord webhook validator allows official hosts and rejects SSRF URLs")
    void discordUrlValidationAndMasking() {
        DiscordWebhookService service = new DiscordWebhookService(
                Mockito.mock(RallyDiscordWebhookRepository.class),
                Mockito.mock(RallyQueryService.class),
                Mockito.mock(DiscordWebhookHttpClient.class),
                new MailConfigProperties("", "", "https://joinrally.dev", "auto"),
                new ObjectMapper()
        );

        String normalized = service.validateAndNormalizeWebhookUrl(
                "https://discord.com/api/webhooks/123456789012345678/AbCdEfGhIjKlMnOpQrStUvWxYz123456/"
        );
        assertThat(normalized)
                .isEqualTo("https://discord.com/api/webhooks/123456789012345678/AbCdEfGhIjKlMnOpQrStUvWxYz123456");
        assertThat(service.maskWebhookUrl(normalized))
                .isEqualTo("https://discord.com/api/webhooks/123456789012345678/••••••••3456");

        assertThatThrownBy(() -> service.validateAndNormalizeWebhookUrl("http://discord.com/api/webhooks/123456789012/abcdefghijkl"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.validateAndNormalizeWebhookUrl("https://169.254.169.254/api/webhooks/123456789012/abcdefghijkl"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.validateAndNormalizeWebhookUrl("https://evil.example/api/webhooks/123456789012/abcdefghijkl"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.validateAndNormalizeWebhookUrl("https://discord.com/api/webhooks/123456789012/abcdefghijkl?wait=true"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("CalendarIcsBuilder escapes RFC 5545 text and builds Google Calendar template link")
    void calendarBuilderProducesValidIcsAndGoogleUrl() {
        CalendarIcsBuilder builder = new CalendarIcsBuilder();
        Instant startAt = Instant.parse("2026-12-28T15:30:00Z");
        String ics = builder.buildMeetingIcs(
                "sched-1",
                "Rally Sprint, Review; Demo",
                "Line 1\nLine 2",
                "https://joinrally.dev/rallies/123/workspace/meetings",
                startAt,
                45
        );

        assertThat(ics)
                .contains("BEGIN:VCALENDAR")
                .contains("DTSTART:20261228T153000Z")
                .contains("DTEND:20261228T161500Z")
                .contains("SUMMARY:Rally Sprint\\, Review\\; Demo")
                .contains("DESCRIPTION:Line 1\\nLine 2")
                .contains("END:VCALENDAR");

        String gcal = builder.buildGoogleCalendarUrl(
                "Sprint Planning",
                "Discuss milestones",
                "https://joinrally.dev/rallies/123/workspace/meetings",
                startAt,
                30
        );
        assertThat(gcal)
                .startsWith("https://calendar.google.com/calendar/render?action=TEMPLATE")
                .contains("dates=20261228T153000Z%2F20261228T160000Z")
                .contains("text=Sprint%20Planning");
    }
}
