package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.biller.application.BillerSettings;
import com.paylink.common.config.ConfigProvider;
import com.paylink.support.FakeConfigProvider;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class BillerSettingsTest {

    @Test
    void timeoutComesFromConfiguration() {
        FakeConfigProvider config = new FakeConfigProvider();
        config.set("biller.timeout_seconds", "15");
        BillerSettings settings = new BillerSettings(config);

        assertEquals(15, settings.timeoutSeconds());
    }

    @Test
    void timeoutFallsBackToTenWhenMissingOrInvalid() {
        ConfigProvider missing = key -> {
            throw new IllegalStateException("missing " + key);
        };

        assertEquals(10, new BillerSettings(missing).timeoutSeconds());
    }

    @Test
    void retryDelaysReadCustomList() {
        FakeConfigProvider config = new FakeConfigProvider();
        config.set("unknown.retry_minutes", "2, 10 ,30");
        BillerSettings settings = new BillerSettings(config);

        assertEquals(List.of(Duration.ofMinutes(2), Duration.ofMinutes(10), Duration.ofMinutes(30)),
                settings.retryDelays());
    }

    @Test
    void retryDelaysSkipZeroNegativeAndNonNumericParts() {
        FakeConfigProvider config = new FakeConfigProvider();
        config.set("unknown.retry_minutes", "0, -5, abc, 7");
        BillerSettings settings = new BillerSettings(config);

        assertEquals(List.of(Duration.ofMinutes(7)), settings.retryDelays());
    }

    @Test
    void retryDelaysFallBackToDefaultsWhenMissing() {
        FakeConfigProvider config = new FakeConfigProvider();
        // FakeConfigProvider has no "unknown.retry_minutes" entry
        BillerSettings settings = new BillerSettings(config);

        assertEquals(List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15)),
                settings.retryDelays());
    }

    @Test
    void retryDelaysFallBackToDefaultsWhenAllPartsAreInvalid() {
        FakeConfigProvider config = new FakeConfigProvider();
        config.set("unknown.retry_minutes", "0, -1, bad");
        BillerSettings settings = new BillerSettings(config);

        assertEquals(List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15)),
                settings.retryDelays());
    }
}