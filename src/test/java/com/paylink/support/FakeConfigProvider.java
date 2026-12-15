package com.paylink.support;

import com.paylink.common.config.ConfigProvider;
import java.util.HashMap;
import java.util.Map;

/**
 * Configuration values for tests. The defaults are the same as the values in the database migration V7.
 */
public class FakeConfigProvider implements ConfigProvider {

    private final Map<String, String> values = new HashMap<>();

    public FakeConfigProvider() {
        values.put("limit.single.min", "5.00");
        values.put("limit.single.max", "10000.00");
        values.put("limit.daily.basic", "5000.00");
        values.put("limit.daily.verified", "30000.00");
        values.put("velocity.max_payments", "5");
        values.put("velocity.window_seconds", "60");
        values.put("velocity.block_minutes", "10");
    }

    public void set(String key, String value) {
        values.put(key, value);
    }

    @Override
    public String get(String key) {
        String value = values.get(key);
        if (value == null) {
            throw new IllegalStateException("Missing configuration value: " + key);
        }
        return value;
    }
}
