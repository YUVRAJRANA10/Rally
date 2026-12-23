package com.rally.profile.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Canonical serialization and normalization helpers for profile weekday availability.
 */
public final class ProfileAvailabilityDays {

    public static final List<String> WEEKDAY_ORDER = List.of(
            "MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"
    );

    private static final Set<String> VALID_DAYS = Set.copyOf(WEEKDAY_ORDER);

    private ProfileAvailabilityDays() {
    }

    public static String serialize(List<String> days) {
        if (days == null || days.isEmpty()) {
            return null;
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String day : days) {
            if (day == null) {
                continue;
            }
            String token = day.trim().toUpperCase(Locale.ROOT);
            if (VALID_DAYS.contains(token)) {
                normalized.add(token);
            }
        }
        if (normalized.isEmpty()) {
            return null;
        }
        List<String> ordered = new ArrayList<>();
        for (String weekday : WEEKDAY_ORDER) {
            if (normalized.contains(weekday)) {
                ordered.add(weekday);
            }
        }
        return String.join(",", ordered);
    }

    public static List<String> parse(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        Set<String> seen = new LinkedHashSet<>();
        Arrays.stream(stored.split(","))
                .map(String::trim)
                .map(s -> s.toUpperCase(Locale.ROOT))
                .filter(VALID_DAYS::contains)
                .forEach(seen::add);

        List<String> ordered = new ArrayList<>();
        for (String weekday : WEEKDAY_ORDER) {
            if (seen.contains(weekday)) {
                ordered.add(weekday);
            }
        }
        return List.copyOf(ordered);
    }
}
