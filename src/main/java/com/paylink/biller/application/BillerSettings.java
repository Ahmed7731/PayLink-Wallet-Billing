package com.paylink.biller.application;

import com.paylink.common.config.ConfigProvider;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Reads biller timeout and retry delays from config_setting through ConfigProvider (FR-13, FR-24). */
public class BillerSettings {

    private final ConfigProvider config;

    public BillerSettings(ConfigProvider config) {
        this.config = config;
    }

    public int timeoutSeconds() {
        try {
            return config.getInt("biller.timeout_seconds");
        } catch (RuntimeException e) {
            return 10;
        }
    }

    public List<Duration> retryDelays() {
        String value;
        try {
            value = config.get("unknown.retry_minutes");
        } catch (RuntimeException e) {
            value = null;
        }
        List<Duration> result = new ArrayList<>();
        if (value != null) {
            for (String part : value.split(",")) {
                try {
                    int minutes = Integer.parseInt(part.trim());
                    if (minutes > 0) {
                        result.add(Duration.ofMinutes(minutes));
                    }
                } catch (NumberFormatException ignored) {
                    // skip invalid part
                }
            }
        }
        if (result.isEmpty()) {
            result.add(Duration.ofMinutes(1));
            result.add(Duration.ofMinutes(5));
            result.add(Duration.ofMinutes(15));
        }
        return result;
    }
}