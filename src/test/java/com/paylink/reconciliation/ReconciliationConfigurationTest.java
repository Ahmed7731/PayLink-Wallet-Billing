package com.paylink.reconciliation;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.paylink.common.audit.AuditRecorder;
import com.paylink.common.events.EventPublisher;
import com.paylink.payment.api.PaymentService;
import com.paylink.reconciliation.api.ReconciliationService;
import com.paylink.reconciliation.application.ReconciliationStore;
import com.paylink.reconciliation.application.SettlementFileParser;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

class ReconciliationConfigurationTest {

    private final ReconciliationConfiguration configuration = new ReconciliationConfiguration();

    @Test
    void reconciliationStoreIsCreatedFromJdbcAndTransactionManager() {
        ReconciliationStore store = configuration.reconciliationStore(
                Mockito.mock(JdbcTemplate.class),
                Mockito.mock(PlatformTransactionManager.class));

        assertNotNull(store);
    }

    @Test
    void settlementFileParserIsCreated() {
        SettlementFileParser parser = configuration.settlementFileParser();

        assertNotNull(parser);
    }

    @Test
    void reconciliationServiceIsCreatedWithAllDependencies() {
        ReconciliationStore store = Mockito.mock(ReconciliationStore.class);

        ReconciliationService service = configuration.reconciliationService(
                store,
                Mockito.mock(PaymentService.class),
                Mockito.mock(EventPublisher.class),
                Mockito.mock(AuditRecorder.class),
                Clock.systemUTC());

        assertNotNull(service);
    }
}