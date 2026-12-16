package com.paylink.common.config;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** Storage of the configuration values that an admin may change. */
public interface ConfigStore {

    /** Runs the work in one database transaction, so a change and its audit record are saved together. */
    <T> T inTransaction(Supplier<T> work);

    List<ConfigEntry> findAll();

    Optional<ConfigEntry> find(String key);

    void update(String key, String value, Instant now);
}
