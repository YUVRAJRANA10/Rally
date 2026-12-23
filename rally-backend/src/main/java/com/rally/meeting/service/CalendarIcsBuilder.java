package com.rally.meeting.service;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

@Component
public class CalendarIcsBuilder {

    private static final DateTimeFormatter ICS_TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    public String buildMeetingIcs(
            String uid,
            String summary,
            String description,
            String meetingUrl,
            Instant startAt,
            int durationMinutes) {
        Instant endAt = startAt.plus(durationMinutes, ChronoUnit.MINUTES);
        StringBuilder sb = new StringBuilder();
        sb.append("BEGIN:VCALENDAR\r\n");
        sb.append("VERSION:2.0\r\n");
        sb.append("PRODID:-//Rally//Workspace Meetings//EN\r\n");
        sb.append("CALSCALE:GREGORIAN\r\n");
        sb.append("METHOD:PUBLISH\r\n");
        sb.append("BEGIN:VEVENT\r\n");
        sb.append("UID:").append(escapeText(uid)).append("@joinrally.dev\r\n");
        sb.append("DTSTAMP:").append(ICS_TIMESTAMP_FORMAT.format(Instant.now())).append("\r\n");
        sb.append("DTSTART:").append(ICS_TIMESTAMP_FORMAT.format(startAt)).append("\r\n");
        sb.append("DTEND:").append(ICS_TIMESTAMP_FORMAT.format(endAt)).append("\r\n");
        sb.append("SUMMARY:").append(escapeText(summary)).append("\r\n");
        if (StringUtils.hasText(description)) {
            sb.append("DESCRIPTION:").append(escapeText(description)).append("\r\n");
        }
        if (StringUtils.hasText(meetingUrl)) {
            sb.append("LOCATION:").append(escapeText(meetingUrl)).append("\r\n");
            sb.append("URL:").append(escapeText(meetingUrl)).append("\r\n");
        }
        sb.append("END:VEVENT\r\n");
        sb.append("END:VCALENDAR\r\n");
        return sb.toString();
    }

    public String buildGoogleCalendarUrl(
            String summary,
            String description,
            String meetingUrl,
            Instant startAt,
            int durationMinutes) {
        Instant endAt = startAt.plus(durationMinutes, ChronoUnit.MINUTES);
        String dates = ICS_TIMESTAMP_FORMAT.format(startAt) + "/" + ICS_TIMESTAMP_FORMAT.format(endAt);
        return "https://calendar.google.com/calendar/render?action=TEMPLATE"
                + "&text=" + urlEncode(summary)
                + "&dates=" + urlEncode(dates)
                + "&details=" + urlEncode(description != null ? description : "")
                + "&location=" + urlEncode(meetingUrl != null ? meetingUrl : "");
    }

    private String escapeText(String raw) {
        if (raw == null) {
            return "";
        }
        return raw
                .replace("\\", "\\\\")
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .replace("\n", "\\n")
                .replace(",", "\\,")
                .replace(";", "\\;");
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
