package com.paylink.common.config;

import com.paylink.common.audit.AuditRecorder;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Connects the configuration admin service to its storage. */
@Configuration
public class ConfigAdminConfiguration {

    @Bean
    public ConfigAdminService configAdminService(ConfigStore store, AuditRecorder audit, Clock clock) {
        return new ConfigAdminService(store, audit, clock);
    }
}
