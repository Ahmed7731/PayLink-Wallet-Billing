package com.paylink.accounts;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.HoldView;
import com.paylink.accounts.api.InsufficientFundsException;
import com.paylink.accounts.api.WalletBalance;
import com.paylink.common.Money;
import com.paylink.support.WalletFixture;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * TDD feature: the balance of a wallet never goes negative.
 */
class WalletNeverNegativeTest {

    private WalletFixture fixture;
    private UUID wallet;

    @BeforeEach
    void setUp() {
        fixture = new WalletFixture();
        wallet = fixture.walletWithBalance("400.00");
    }

    @Test
    void holdingMoreThanTheAvailableBalanceIsRefused() {
        InsufficientFundsException error = assertThrows(InsufficientFundsException.class,
                () -> fixture.service.reserve(wallet, UUID.randomUUID(), Money.of("400.01"), "payment-service"));

        assertEquals("INSUFFICIENT_FUNDS", error.code());
        assertEquals(409, error.status());
    }

    @Test
    void aRefusedHoldChangesNothing() {
        assertThrows(InsufficientFundsException.class,
                () -> fixture.service.reserve(wallet, UUID.randomUUID(), Money.of("500.00"), "payment-service"));

        WalletBalance balance = fixture.service.getBalance(wallet);
        assertEquals(Money.of("400.00"), balance.available());
        assertEquals(Money.ZERO, balance.held());
        assertEquals(1, fixture.service.getHistory(wallet, 0, 50).size());
    }

    @Test
    void holdingTheExactBalanceIsAllowedAndLeavesZero() {
        HoldView hold = fixture.service.reserve(wallet, UUID.randomUUID(), Money.of("400.00"), "payment-service");

        WalletBalance balance = fixture.service.getBalance(wallet);
        assertEquals(Money.of("400.00"), hold.amount());
        assertEquals(Money.ZERO, balance.available());
        assertEquals(Money.of("400.00"), balance.held());
    }

    @Test
    void theSecondHoldIsRefusedWhenTheFirstUsedTheMoney() {
        fixture.service.reserve(wallet, UUID.randomUUID(), Money.of("352.50"), "payment-service");

        assertThrows(InsufficientFundsException.class,
                () -> fixture.service.reserve(wallet, UUID.randomUUID(), Money.of("352.50"), "payment-service"));

        WalletBalance balance = fixture.service.getBalance(wallet);
        assertEquals(Money.of("47.50"), balance.available());
        assertEquals(Money.of("352.50"), balance.held());
        assertFalse(balance.available().isNegative());
    }

    @Test
    void emptyWalletCannotHoldAnything() {
        UUID empty = fixture.walletWithBalance("0.00");
        assertThrows(InsufficientFundsException.class,
                () -> fixture.service.reserve(empty, UUID.randomUUID(), Money.of("0.01"), "payment-service"));
    }

    @Test
    void zeroOrNegativeAmountsAreRefused() {
        assertApiError(400, "INVALID_AMOUNT",
                () -> fixture.service.reserve(wallet, UUID.randomUUID(), Money.ZERO, "payment-service"));
        assertApiError(400, "INVALID_AMOUNT",
                () -> fixture.service.reserve(wallet, UUID.randomUUID(), Money.of("-10.00"), "payment-service"));
        assertTrue(fixture.service.getBalance(wallet).available().isPositive());
    }

    @Test
    void unknownWalletIsNotFound() {
        assertApiError(404, "WALLET_NOT_FOUND",
                () -> fixture.service.reserve(UUID.randomUUID(), UUID.randomUUID(), Money.of("5.00"), "payment-service"));
    }
}
