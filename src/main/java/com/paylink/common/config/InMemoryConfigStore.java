package com.paylink.common.config;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Keeps the configuration in memory and is also a ConfigProvider, so a change is visible to the modules at once.
 * For unit tests: it is not a Spring bean. It starts with the same values as the database migration V7.
 */
public class InMemoryConfigStore implements ConfigStore, ConfigProvider {

    private final Map<String, ConfigEntry> entries = new TreeMap<>();

    public InMemoryConfigStore(Instant now) {
        String[][] defaults = {
            {"limit.daily.basic", "5000.00"}, {"limit.daily.verified", "30000.00"},
            {"limit.single.min", "5.00"}, {"limit.single.max", "10000.00"},
            {"velocity.max_payments", "5"}, {"velocity.window_seconds", "60"}, {"velocity.block_minutes", "10"},
            {"fee.fixed.amount", "2.50"}, {"fee.percent.rate", "0.0150"}, {"fee.percent.min", "1.00"},
            {"fee.tier.threshold", "200.00"}, {"fee.tier.low", "2.00"}, {"fee.tier.high", "4.00"},
            {"commission.rate", "0.40"}, {"biller.timeout_seconds", "10"}, {"unknown.retry_minutes", "1,5,15"},
            {"notification.max_retries", "3"}, {"inquiry.validity_minutes", "10"}};
        for (String[] pair : defaults) {
            entries.put(pair[0], new ConfigEntry(pair[0], pair[1], now));
        }
    }

    @Override
    public synchronized <T> T inTransaction(Supplier<T> work) {
        return work.get();
    }

    @Override
    public synchronized List<ConfigEntry> findAll() {
        return List.copyOf(entries.values());
    }

    @Override
    public synchronized Optional<ConfigEntry> find(String key) {
        return Optional.ofNullable(entries.get(key));
    }

    @Override
    public synchronized void update(String key, String value, Instant now) {
        entries.put(key, new ConfigEntry(key, value, now));
    }

    @Override
    public synchronized String get(String key) {
        ConfigEntry entry = entries.get(key);
        if (entry == null) {
            throw new IllegalStateException("Missing configuration value: " + key);
        }
        return entry.value();
    }
}
