package com.paylink.common.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Beans shared by all modules. Modules ask for this Clock instead of calling Instant.now(),
 * so tests can use a fixed time.
 */
@Configuration
public class CommonConfiguration {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
