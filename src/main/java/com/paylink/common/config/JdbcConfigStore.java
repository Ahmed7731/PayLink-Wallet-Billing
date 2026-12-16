package com.paylink.common.config;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Reads and writes the table config_setting. */
@Repository
public class JdbcConfigStore implements ConfigStore {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public JdbcConfigStore(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return tx.execute(status -> work.get());
    }

    @Override
    public List<ConfigEntry> findAll() {
        return jdbc.query("SELECT setting_key, setting_value, updated_at FROM config_setting ORDER BY setting_key",
                (rs, rowNum) -> new ConfigEntry(rs.getString(1), rs.getString(2), rs.getTimestamp(3).toInstant()));
    }

    @Override
    public Optional<ConfigEntry> find(String key) {
        return jdbc.query("SELECT setting_key, setting_value, updated_at FROM config_setting WHERE setting_key = ?",
                (rs, rowNum) -> new ConfigEntry(rs.getString(1), rs.getString(2), rs.getTimestamp(3).toInstant()),
                key).stream().findFirst();
    }

    @Override
    public void update(String key, String value, Instant now) {
        jdbc.update("UPDATE config_setting SET setting_value = ?, updated_at = ? WHERE setting_key = ?", value,
                Timestamp.from(now), key);
    }
}
