package com.paylink.common;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.RegisterCommand;
import com.paylink.accounts.application.AccountServiceImpl;
import com.paylink.accounts.infrastructure.memory.InMemoryAccountStore;
import com.paylink.common.audit.InMemoryAuditRecorder;
import com.paylink.common.config.ConfigAdminService;
import com.paylink.common.config.ConfigEntry;
import com.paylink.common.config.InMemoryConfigStore;
import com.paylink.common.web.ConfigController;
import com.paylink.common.web.ConfigController.UpdateRequest;
import com.paylink.fraud.api.FraudContext;
import com.paylink.fraud.application.FraudCheckServiceImpl;
import com.paylink.fraud.infrastructure.memory.InMemoryPaymentActivity;
import com.paylink.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfigAdminServiceTest {

    private MutableClock clock;
    private InMemoryConfigStore store;
    private InMemoryAuditRecorder audit;
    private ConfigAdminService service;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-10T10:00:00Z"));
        store = new InMemoryConfigStore(clock.instant());
        audit = new InMemoryAuditRecorder();
        service = new ConfigAdminService(store, audit, clock);
    }

    @Test
    void adminCanReadAllValuesAndOneValue() {
        assertTrue(service.list().size() >= 18);
        assertEquals("5000.00", service.get("limit.daily.basic").value());
        assertApiError(404, "CONFIG_KEY_UNKNOWN", () -> service.get("no.such.key"));
    }

    @Test
    void changeIsSavedCleanedAndAudited() {
        clock.advance(Duration.ofMinutes(5));

        ConfigEntry changed = service.update("limit.daily.basic", "6000", "Raised for the pilot", "admin1");

        assertEquals("6000.00", changed.value());
        assertEquals(clock.instant(), changed.updatedAt());
        InMemoryAuditRecorder.Entry entry = audit.entries().get(0);
        assertEquals("UPDATE_CONFIG", entry.action());
        assertEquals("config_setting", entry.entityType());
        assertEquals("limit.daily.basic", entry.entityId());
        assertEquals("admin1", entry.actorId());
        assertTrue(entry.reason().contains("5000.00 -> 6000.00"));
    }

    @Test
    void aReasonIsRequired() {
        assertApiError(400, "REASON_REQUIRED", () -> service.update("limit.daily.basic", "6000", " ", "admin1"));
        assertEquals("5000.00", service.get("limit.daily.basic").value());
    }

    @Test
    void invalidValuesAreRefusedAndNothingChanges() {
        assertApiError(400, "INVALID_CONFIG_VALUE", () -> service.update("limit.daily.basic", "abc", "x", "a"));
        assertApiError(400, "INVALID_CONFIG_VALUE", () -> service.update("limit.daily.basic", "10.005", "x", "a"));
        assertApiError(400, "INVALID_CONFIG_VALUE", () -> service.update("limit.daily.basic", "-1", "x", "a"));
        assertApiError(400, "INVALID_CONFIG_VALUE", () -> service.update("limit.daily.basic", "0", "x", "a"));
        assertApiError(400, "INVALID_CONFIG_VALUE", () -> service.update("commission.rate", "1.5", "x", "a"));
        assertApiError(400, "INVALID_CONFIG_VALUE", () -> service.update("velocity.max_payments", "0", "x", "a"));
        assertApiError(400, "INVALID_CONFIG_VALUE", () -> service.update("velocity.max_payments", "2.5", "x", "a"));
        assertApiError(400, "INVALID_CONFIG_VALUE", () -> service.update("unknown.retry_minutes", "1,x,15", "x", "a"));
        assertApiError(400, "INVALID_CONFIG_VALUE", () -> service.update("limit.daily.basic", " ", "x", "a"));
        assertApiError(404, "CONFIG_KEY_UNKNOWN", () -> service.update("no.such.key", "1", "x", "a"));
        assertEquals("5000.00", service.get("limit.daily.basic").value());
        assertTrue(audit.entries().isEmpty());
    }

    @Test
    void ratesCountersAndListsAreCleaned() {
        assertEquals("0.5000", service.update("commission.rate", "0.5", "Test", "admin1").value());
        assertEquals("7", service.update("velocity.max_payments", " 7 ", "Test", "admin1").value());
        assertEquals("2,10,30", service.update("unknown.retry_minutes", "2, 10 ,30", "Test", "admin1").value());
        assertEquals("3.00", service.update("fee.fixed.amount", "3", "Test", "admin1").value());
    }

    @Test
    void relatedLimitsMustStayInOrder() {
        assertApiError(409, "CONFIG_CONFLICT", () -> service.update("limit.single.min", "20000", "x", "a"));
        assertApiError(409, "CONFIG_CONFLICT", () -> service.update("limit.single.max", "4", "x", "a"));
        assertApiError(409, "CONFIG_CONFLICT", () -> service.update("limit.daily.verified", "4000", "x", "a"));
        assertApiError(409, "CONFIG_CONFLICT", () -> service.update("limit.daily.basic", "40000", "x", "a"));
        assertEquals("5.00", service.get("limit.single.min").value());
    }

    @Test
    void controllerPassesTheActorAndReason() {
        ConfigController controller = new ConfigController(service);

        ConfigEntry changed = controller.update("limit.single.max", new UpdateRequest("9000", "Lower maximum"),
                "admin2");

        assertEquals("9000.00", changed.value());
        assertEquals("9000.00", controller.get("limit.single.max").value());
        assertTrue(controller.list().stream().anyMatch(e -> e.key().equals("limit.single.max")));
        assertEquals("admin2", audit.entries().get(0).actorId());
    }

    /** NFR-7 and FR-24: a changed limit is used by the next payment check, without a restart. */
    @Test
    void aChangedLimitIsUsedByTheNextFraudCheckWithoutRestart() {
        AccountServiceImpl accounts = new AccountServiceImpl(new InMemoryAccountStore(), audit, clock);
        AccountView sara = accounts.registerCustomer(
                new RegisterCommand("Sara Ali", "01012345678", null, "S3cret-pass", null));
        FraudCheckServiceImpl fraud = new FraudCheckServiceImpl(accounts, store, new InMemoryPaymentActivity(), clock);
        FraudContext context = new FraudContext(sara.id(), Money.of("5500.00"), UUID.randomUUID());

        assertEquals("DAILY_LIMIT_EXCEEDED", fraud.check(context).code());

        service.update("limit.daily.basic", "6000", "Pilot", "admin1");

        assertTrue(fraud.check(context).passed());
    }
}
