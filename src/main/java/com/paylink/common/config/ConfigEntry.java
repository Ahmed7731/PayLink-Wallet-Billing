package com.paylink.common.config;

import java.time.Instant;

/** One business rule stored in the table config_setting. */
public record ConfigEntry(String key, String value, Instant updatedAt) {
}
