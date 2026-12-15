package com.paylink.fraud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.BlockSource;
import com.paylink.accounts.api.RegisterCommand;
import com.paylink.accounts.application.AccountServiceImpl;
import com.paylink.accounts.infrastructure.memory.InMemoryAccountStore;
import com.paylink.common.Money;
import com.paylink.common.audit.InMemoryAuditRecorder;
import com.paylink.fraud.api.FraudContext;
import com.paylink.fraud.api.FraudResult;
import com.paylink.fraud.application.FraudCheckServiceImpl;
import com.paylink.fraud.infrastructure.memory.InMemoryPaymentActivity;
import com.paylink.support.FakeConfigProvider;
import com.paylink.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FraudRulesTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    private MutableClock clock;
    private FakeConfigProvider config;
    private InMemoryPaymentActivity activity;
    private AccountServiceImpl accounts;
    private FraudCheckServiceImpl fraud;
    private UUID customer;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(NOW);
        config = new FakeConfigProvider();
        activity = new InMemoryPaymentActivity();
        accounts = new AccountServiceImpl(new InMemoryAccountStore(), new InMemoryAuditRecorder(), clock);
        fraud = new FraudCheckServiceImpl(accounts, config, activity, clock);
        AccountView sara = accounts.registerCustomer(
                new RegisterCommand("Sara Ali", "01012345678", null, "S3cret-pass", null));
        customer = sara.id();
    }

    private FraudResult check(String amount) {
        return fraud.check(new FraudContext(customer, Money.of(amount), UUID.randomUUID()));
    }

    private void assertRejected(String code, FraudResult result) {
        assertFalse(result.passed(), "payment should be rejected");
        assertEquals(code, result.code());
        assertTrue(result.reason() != null && !result.reason().isBlank());
    }

    @Test
    void normalPaymentPasses() {
        assertTrue(check("350.00").passed());
    }

    @Test
    void blockedAccountIsRejected() {
        accounts.blockAccount(customer, BlockSource.SUPPORT, "Under review", null, "support1");
        assertRejected("ACCOUNT_BLOCKED", check("350.00"));
    }

    @Test
    void singlePaymentLimitsAreEnforced() {
        long requestId = accounts.requestVerification(customer).id();
        accounts.approveVerification(requestId, null, "admin");

        assertRejected("AMOUNT_TOO_LOW", check("4.99"));
        assertTrue(check("5.00").passed());
        assertTrue(check("10000.00").passed());
        assertRejected("AMOUNT_TOO_HIGH", check("10000.01"));
    }

    @Test
    void basicDailyLimitAllowsExactlyTheLimit() {
        activity.add(customer, Money.of("4900.00"), "COMPLETED", NOW.minus(Duration.ofHours(1)));

        assertTrue(check("100.00").passed());
        assertRejected("DAILY_LIMIT_EXCEEDED", check("100.01"));
    }

    @Test
    void onlyPaymentsThatUseTheAllowanceAreCounted() {
        activity.add(customer, Money.of("4000.00"), "REJECTED", NOW.minus(Duration.ofHours(1)));
        activity.add(customer, Money.of("4000.00"), "FAILED", NOW.minus(Duration.ofHours(1)));
        activity.add(customer, Money.of("4000.00"), "REFUNDED", NOW.minus(Duration.ofHours(1)));
        assertTrue(check("5000.00").passed());

        activity.add(customer, Money.of("100.00"), "UNKNOWN", NOW.minus(Duration.ofHours(1)));
        activity.add(customer, Money.of("100.00"), "FUNDS_HELD", NOW.minus(Duration.ofHours(1)));
        activity.add(customer, Money.of("100.00"), "SENT_TO_BILLER", NOW.minus(Duration.ofHours(1)));
        assertRejected("DAILY_LIMIT_EXCEEDED", check("4700.01"));
        assertTrue(check("4700.00").passed());
    }

    @Test
    void verifiedCustomersHaveTheHigherLimit() {
        long requestId = accounts.requestVerification(customer).id();
        accounts.approveVerification(requestId, null, "admin");
        activity.add(customer, Money.of("9000.00"), "COMPLETED", NOW.minus(Duration.ofHours(1)));

        assertTrue(check("10000.00").passed());
        activity.add(customer, Money.of("20000.00"), "COMPLETED", NOW.minus(Duration.ofHours(2)));
        assertRejected("DAILY_LIMIT_EXCEEDED", check("1000.01"));
    }

    @Test
    void theDayIsACalendarDayInCairo() {
        clock.set(Instant.parse("2026-12-10T22:30:00Z"));
        activity.add(customer, Money.of("5000.00"), "COMPLETED", Instant.parse("2026-12-10T21:59:00Z"));
        assertTrue(check("5000.00").passed(), "a payment before midnight in Cairo belongs to the previous day");

        activity.add(customer, Money.of("1.00"), "COMPLETED", Instant.parse("2026-12-10T22:01:00Z"));
        assertRejected("DAILY_LIMIT_EXCEEDED", check("5000.00"));
    }

    @Test
    void thePaymentBeingCheckedIsNotCountedTwice() {
        UUID payment = UUID.randomUUID();
        activity.add(customer, Money.of("4900.00"), "COMPLETED", NOW.minus(Duration.ofHours(1)));

        FraudResult result = fraud.check(new FraudContext(customer, Money.of("100.00"), payment));

        assertTrue(result.passed());
    }

    @Test
    void sixthPaymentInOneMinuteIsRejectedAndBlocksTheAccount() {
        for (int i = 0; i < 5; i++) {
            activity.add(customer, Money.of("10.00"), "COMPLETED", NOW.minusSeconds(10L * (i + 1)));
        }

        FraudResult result = check("10.00");

        assertRejected("VELOCITY_LIMIT", result);
        assertTrue(accounts.isBlocked(customer));
        assertEquals(BlockSource.VELOCITY_RULE, accounts.listBlocks(customer).get(0).source());
    }

    @Test
    void fifthPaymentInOneMinuteStillPasses() {
        for (int i = 0; i < 4; i++) {
            activity.add(customer, Money.of("10.00"), "COMPLETED", NOW.minusSeconds(10L * (i + 1)));
        }
        assertTrue(check("10.00").passed());
        assertFalse(accounts.isBlocked(customer));
    }

    @Test
    void oldPaymentsDoNotCountForTheVelocityRule() {
        for (int i = 0; i < 5; i++) {
            activity.add(customer, Money.of("10.00"), "COMPLETED", NOW.minusSeconds(61));
        }
        assertTrue(check("10.00").passed());
    }

    @Test
    void rejectedPaymentsCountAsStartedForTheVelocityRule() {
        for (int i = 0; i < 5; i++) {
            activity.add(customer, Money.of("10.00"), "REJECTED", NOW.minusSeconds(5));
        }
        assertRejected("VELOCITY_LIMIT", check("10.00"));
    }

    @Test
    void velocityBlockEndsAfterTenMinutes() {
        for (int i = 0; i < 5; i++) {
            activity.add(customer, Money.of("10.00"), "COMPLETED", NOW.minusSeconds(5));
        }
        assertRejected("VELOCITY_LIMIT", check("10.00"));

        clock.advance(Duration.ofMinutes(9));
        assertRejected("ACCOUNT_BLOCKED", check("10.00"));
        clock.advance(Duration.ofMinutes(2));
        assertTrue(check("10.00").passed());
    }

    @Test
    void theFirstRuleThatRejectsWins() {
        accounts.blockAccount(customer, BlockSource.SUPPORT, "Under review", null, "support1");
        assertRejected("ACCOUNT_BLOCKED", check("99999.00"));
    }

    @Test
    void limitsComeFromConfigurationAndChangeWithoutRestart() {
        assertRejected("DAILY_LIMIT_EXCEEDED", check("5000.01"));

        config.set("limit.daily.basic", "6000.00");

        assertTrue(check("5000.01").passed());
    }
}
