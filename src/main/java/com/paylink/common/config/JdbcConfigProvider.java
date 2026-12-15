package com.paylink.common.config;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Reads config_setting from the database.
 */
@Repository
public class JdbcConfigProvider implements ConfigProvider {

    private final JdbcTemplate jdbc;

    public JdbcConfigProvider(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String get(String key) {
        List<String> values = jdbc.query("SELECT setting_value FROM config_setting WHERE setting_key = ?",
                (rs, rowNum) -> rs.getString(1), key);
        if (values.isEmpty()) {
            throw new IllegalStateException("Missing configuration value: " + key);
        }
        return values.get(0);
    }
}
