package com.healthos.healthos.service;

import com.healthos.healthos.dto.FlaggedValue;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Small phrases shared by the dashboard and the assistant. */
final class Wording {

    private static final Set<String> ACRONYMS = Set.of("tsh", "ldl", "hdl", "hba1c", "a1c", "wbc", "rbc", "crp", "alt", "ast", "hb", "fbs", "rbs");

    /** "See a doctor about your K" helps nobody. */
    private static final Map<String, String> SYMBOLS = Map.of("k", "potassium", "na", "sodium", "hb", "hemoglobin", "hgb", "hemoglobin");

    private Wording() {
    }

    /** "vitamin_d" becomes "Vitamin D", "tsh" becomes "TSH". */
    static String marker(String raw) {
        String text = markerInSentence(raw);
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    static String markerInSentence(String raw) {
        String symbol = SYMBOLS.get(raw.trim().toLowerCase(Locale.ROOT));
        if (symbol != null) {
            return symbol;
        }
        StringBuilder out = new StringBuilder();
        for (String word : raw.replace('_', ' ').trim().split("\\s+")) {
            String lower = word.toLowerCase(Locale.ROOT);
            String shown = lower;
            if (lower.equals("hba1c")) {
                shown = "HbA1c";
            } else if (ACRONYMS.contains(lower) || lower.matches("\\p{L}\\+?")) {
                shown = lower.toUpperCase(Locale.ROOT);
            }
            out.append(out.isEmpty() ? "" : " ").append(shown);
        }
        return out.toString();
    }

    /** AI-read values may already carry their unit. */
    static String amount(FlaggedValue value) {
        String unit = value.unit();
        return unit == null || unit.isBlank() || value.value().contains(unit) ? value.value() : value.value() + " " + unit;
    }

    static String direction(FlaggedValue value) {
        return "high".equalsIgnoreCase(value.status()) ? "above the reference range" : "below the reference range";
    }

    static String ago(Instant then) {
        long minutes = Math.max(0, Duration.between(then, Instant.now()).toMinutes());
        if (minutes < 2) {
            return "just now";
        }
        if (minutes < 60) {
            return minutes + " minutes ago";
        }
        long hours = minutes / 60;
        if (hours < 48) {
            return hours == 1 ? "1 hour ago" : hours + " hours ago";
        }
        return hours / 24 + " days ago";
    }
}
