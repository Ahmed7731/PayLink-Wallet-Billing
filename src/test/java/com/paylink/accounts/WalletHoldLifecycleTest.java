package com.paylink.accounts;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.Bucket;
import com.paylink.accounts.api.EntryType;
import com.paylink.accounts.api.HoldStatus;
import com.paylink.accounts.api.HoldView;
import com.paylink.accounts.api.LedgerEntryView;
import com.paylink.accounts.api.WalletBalance;
import com.paylink.common.Money;
import com.paylink.support.WalletFixture;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The life of a hold: reserve, then capture (payment completed) or release (payment failed).
 */
class WalletHoldLifecycleTest {

    private static final String ACTOR = "payment-service";

    private WalletFixture fixture;
    private UUID wallet;
    private UUID payment;

    @BeforeEach
    void setUp() {
        fixture = new WalletFixture();
        wallet = fixture.walletWithBalance("1000.00");
        payment = UUID.randomUUID();
    }

    private WalletBalance balance() {
        return fixture.service.getBalance(wallet);
    }

    @Test
    void reserveMovesMoneyFromAvailableToHeld() {
        HoldView hold = fixture.service.reserve(wallet, payment, Money.of("352.50"), ACTOR);

        assertEquals(HoldStatus.ACTIVE, hold.status());
        assertEquals(Money.of("647.50"), balance().available());
        assertEquals(Money.of("352.50"), balance().held());
    }

    @Test
    void reserveWritesTwoLedgerEntriesForThePayment() {
        fixture.service.reserve(wallet, payment, Money.of("352.50"), ACTOR);

        List<LedgerEntryView> holdEntries = fixture.service.getHistory(wallet, 0, 50).stream()
                .filter(e -> e.entryType() == EntryType.HOLD).toList();
        assertEquals(2, holdEntries.size());
        assertTrue(holdEntries.stream().allMatch(e -> payment.equals(e.paymentId())));
        assertTrue(holdEntries.stream().anyMatch(
                e -> e.bucket() == Bucket.AVAILABLE && e.amount().equals(Money.of("-352.50"))));
        assertTrue(holdEntries.stream().anyMatch(
                e -> e.bucket() == Bucket.HELD && e.amount().equals(Money.of("352.50"))));
    }

    @Test
    void reservingTheSamePaymentTwiceHoldsTheMoneyOnce() {
        HoldView first = fixture.service.reserve(wallet, payment, Money.of("352.50"), ACTOR);
        HoldView second = fixture.service.reserve(wallet, payment, Money.of("352.50"), ACTOR);

        assertEquals(first.id(), second.id());
        assertEquals(Money.of("647.50"), balance().available());
        assertEquals(Money.of("352.50"), balance().held());
    }

    @Test
    void reservingTheSamePaymentWithAnotherAmountIsAConflict() {
        fixture.service.reserve(wallet, payment, Money.of("352.50"), ACTOR);

        assertApiError(409, "HOLD_MISMATCH", () -> fixture.service.reserve(wallet, payment, Money.of("10.00"), ACTOR));
    }

    @Test
    void captureSpendsTheHeldMoney() {
        fixture.service.reserve(wallet, payment, Money.of("352.50"), ACTOR);

        fixture.service.capture(payment, ACTOR);

        assertEquals(Money.of("647.50"), balance().available());
        assertEquals(Money.ZERO, balance().held());
        assertTrue(fixture.service.getHistory(wallet, 0, 50).stream().anyMatch(
                e -> e.entryType() == EntryType.CHARGE && e.bucket() == Bucket.HELD
                        && e.amount().equals(Money.of("-352.50"))));
        assertEquals(HoldStatus.CAPTURED, fixture.store.findHoldByPayment(payment).orElseThrow().status());
    }

    @Test
    void releaseGivesTheMoneyBack() {
        fixture.service.reserve(wallet, payment, Money.of("352.50"), ACTOR);

        fixture.service.release(payment, ACTOR, "Biller refused the payment");

        assertEquals(Money.of("1000.00"), balance().available());
        assertEquals(Money.ZERO, balance().held());
        HoldView stored = toView(fixture.store.findHoldByPayment(payment).orElseThrow());
        assertEquals(HoldStatus.RELEASED, stored.status());
        assertNotNull(stored.releasedAt());
    }

    @Test
    void captureAndReleaseTwiceDoNothingTheSecondTime() {
        UUID other = UUID.randomUUID();
        fixture.service.reserve(wallet, payment, Money.of("100.00"), ACTOR);
        fixture.service.reserve(wallet, other, Money.of("50.00"), ACTOR);

        fixture.service.capture(payment, ACTOR);
        fixture.service.capture(payment, ACTOR);
        fixture.service.release(other, ACTOR, "failed");
        fixture.service.release(other, ACTOR, "failed");

        assertEquals(Money.of("900.00"), balance().available());
        assertEquals(Money.ZERO, balance().held());
    }

    @Test
    void aHoldCannotBeBothCapturedAndReleased() {
        UUID captured = UUID.randomUUID();
        UUID released = UUID.randomUUID();
        fixture.service.reserve(wallet, captured, Money.of("100.00"), ACTOR);
        fixture.service.reserve(wallet, released, Money.of("100.00"), ACTOR);
        fixture.service.capture(captured, ACTOR);
        fixture.service.release(released, ACTOR, "failed");

        assertApiError(409, "HOLD_CAPTURED", () -> fixture.service.release(captured, ACTOR, "late failure"));
        assertApiError(409, "HOLD_RELEASED", () -> fixture.service.capture(released, ACTOR));
    }

    @Test
    void captureOrReleaseWithoutAHoldIsNotFound() {
        assertApiError(404, "HOLD_NOT_FOUND", () -> fixture.service.capture(UUID.randomUUID(), ACTOR));
        assertApiError(404, "HOLD_NOT_FOUND", () -> fixture.service.release(UUID.randomUUID(), ACTOR, "x"));
    }

    @Test
    void checkAndReserveCanRunTogetherInsideOneLock() {
        HoldView hold = fixture.service.runLocked(wallet, () -> {
            assertEquals(Money.of("1000.00"), balance().available());
            return fixture.service.reserve(wallet, payment, Money.of("352.50"), ACTOR);
        });

        assertEquals(Money.of("352.50"), hold.amount());
        assertNull(hold.releasedAt());
    }

    @Test
    void everyHoldMovementIsAudited() {
        fixture.service.reserve(wallet, payment, Money.of("352.50"), ACTOR);
        fixture.service.capture(payment, ACTOR);

        List<LedgerEntryView> history = fixture.service.getHistory(wallet, 0, 50);
        for (LedgerEntryView entry : history) {
            boolean audited = fixture.audit.entries().stream().anyMatch(a -> a.entityType().equals("ledger_entry")
                    && a.entityId().equals(String.valueOf(entry.id())));
            assertTrue(audited, "ledger entry " + entry.id() + " has no audit record");
        }
    }

    private static HoldView toView(com.paylink.accounts.domain.Hold h) {
        return new HoldView(h.id(), h.walletId(), h.paymentId(), h.amount(), h.status(), h.createdAt(),
                h.releasedAt());
    }
}
