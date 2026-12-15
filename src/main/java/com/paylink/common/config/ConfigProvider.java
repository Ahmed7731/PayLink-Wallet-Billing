package com.paylink.common.config;

import com.paylink.common.Money;

/**
 * Reads business rules (limits, fees, timeouts) from the table config_setting, so an admin can change them
 * without a redeploy (FR-24). Values are read on every call, so a change is visible at once.
 */
public interface ConfigProvider {

    String get(String key);

    default Money getMoney(String key) {
        return Money.of(get(key));
    }

    default int getInt(String key) {
        return Integer.parseInt(get(key).trim());
    }
}
