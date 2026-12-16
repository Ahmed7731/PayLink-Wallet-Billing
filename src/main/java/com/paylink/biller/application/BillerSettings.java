package com.paylink.biller.application;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

/** Reads biller timeout and retry schedule from config_setting (FR-13, FR-24). */
public class BillerSettings {

    private final JdbcTemplate jdbc;

    public BillerSettings(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int timeoutSeconds() {
        String value = read("biller.timeout_seconds", "10");
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 10;
        }
    }

    /** Returns retry delays (default 1, 5 and 15 minutes). */
    public List<Duration> retryDelays() {
        String value = read("unknown.retry_minutes", "1,5,15");
        List<Duration> result = new ArrayList<>();
        for (String part : value.split(",")) {
            try {
                int minutes = Integer.parseInt(part.trim());
                if (minutes > 0) {
                    result.add(Duration.ofMinutes(minutes));
                }
            } catch (NumberFormatException ignored) {
                // Skip invalid config value.
            }
        }
        if (result.isEmpty()) {
            result.add(Duration.ofMinutes(1));
            result.add(Duration.ofMinutes(5));
            result.add(Duration.ofMinutes(15));
        }
        return result;
    }

    private String read(String key, String fallback) {
        try {
            String value = jdbc.queryForObject(
                    "SELECT setting_value FROM config_setting WHERE setting_key = ?",
                    String.class, key);
            return value == null || value.isBlank() ? fallback : value;
        } catch (Exception e) {
            return fallback;
        }
    }
}