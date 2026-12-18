package com.paylink.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.Clock;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class CommonConfigurationTest {

    @Test
    void clockBeanIsSystemUtc() {
        Clock clock = new CommonConfiguration().clock();

        assertNotNull(clock);
        assertEquals(ZoneOffset.UTC, clock.getZone());
    }
}