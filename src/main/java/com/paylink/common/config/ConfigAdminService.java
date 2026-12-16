package com.paylink.common.config;

import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.paylink.common.audit.AuditRecorder;
import java.time.Clock;
import java.util.List;

/**
 * Lets an admin read and change the business rules without a redeploy (FR-24). A change is checked, saved
 * and audited in one transaction, and the modules read the new value on their next call.
 */
public class ConfigAdminService {

    private final ConfigStore store;
    private final AuditRecorder audit;
    private final Clock clock;

    public ConfigAdminService(ConfigStore store, AuditRecorder audit, Clock clock) {
        this.store = store;
        this.audit = audit;
        this.clock = clock;
    }

    public List<ConfigEntry> list() {
        return store.findAll();
    }

    public ConfigEntry get(String key) {
        return store.find(key).orElseThrow(
                () -> ApiException.notFound("CONFIG_KEY_UNKNOWN", "There is no configuration value named " + key));
    }

    public ConfigEntry update(String key, String value, String reason, String actor) {
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest("REASON_REQUIRED", "A reason is required to change a configuration value");
        }
        String cleaned = ConfigRules.validate(key, value);
        return store.inTransaction(() -> {
            ConfigEntry old = get(key);
            checkRelatedValues(key, cleaned);
            store.update(key, cleaned, clock.instant());
            String note = reason.trim() + " (" + old.value() + " -> " + cleaned + ")";
            audit.record("STAFF", actor, "UPDATE_CONFIG", "config_setting", key,
                    note.length() > 255 ? note.substring(0, 255) : note);
            return get(key);
        });
    }

    /** Pairs of values that must stay in order: minimum and maximum payment, basic and verified daily limit. */
    private void checkRelatedValues(String key, String newValue) {
        mustNotExceed(key, newValue, "limit.single.min", "limit.single.max");
        mustNotExceed(key, newValue, "limit.daily.basic", "limit.daily.verified");
    }

    private void mustNotExceed(String key, String newValue, String lowKey, String highKey) {
        if (!key.equals(lowKey) && !key.equals(highKey)) {
            return;
        }
        Money low = Money.of(key.equals(lowKey) ? newValue : get(lowKey).value());
        Money high = Money.of(key.equals(highKey) ? newValue : get(highKey).value());
        if (low.isGreaterThan(high)) {
            throw ApiException.conflict("CONFIG_CONFLICT", lowKey + " (" + low.amount().toPlainString()
                    + ") cannot be higher than " + highKey + " (" + high.amount().toPlainString() + ")");
        }
    }
}
