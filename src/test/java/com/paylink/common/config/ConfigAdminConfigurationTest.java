package com.paylink.common.config;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import com.paylink.common.audit.AuditRecorder;
import java.time.Clock;
import org.junit.jupiter.api.Test;

class ConfigAdminConfigurationTest {

    @Test
    void configAdminServiceIsCreatedWithItsDependencies() {
        ConfigAdminConfiguration configuration = new ConfigAdminConfiguration();

        ConfigAdminService service = configuration.configAdminService(
                mock(ConfigStore.class), mock(AuditRecorder.class), Clock.systemUTC());

        assertNotNull(service);
    }
}