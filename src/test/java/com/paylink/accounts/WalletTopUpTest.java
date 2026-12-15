package com.paylink.accounts;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.Bucket;
import com.paylink.accounts.api.EntryType;
import com.paylink.accounts.api.LedgerEntryView;
import com.paylink.accounts.api.TopUpCommand;
import com.paylink.accounts.api.TopUpSource;
import com.paylink.accounts.api.WalletBalance;
import com.paylink.accounts.api.WalletService;
import com.paylink.common.Money;
import com.paylink.support.WalletFixture;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WalletTopUpTest {

    private WalletFixture fixture;
    private UUID wallet;

    @BeforeEach
    void setUp() {
        fixture = new WalletFixture();
        wallet = fixture.walletWithBalance("0.00");
    }

    @Test
    void emptyWalletHasZeroBalances() {
        WalletBalance balance = fixture.service.getBalance(wallet);
        assertEquals(Money.ZERO, balance.available());
        assertEquals(Money.ZERO, balance.held());
    }

    @Test
    void cardTopUpAddsToTheAvailableBalance() {
        LedgerEntryView entry = fixture.service.topUp(
                new TopUpCommand(wallet, Money.of("500.00"), TopUpSource.CARD, "4111111111111111", null, "sara"));

        assertEquals(EntryType.TOPUP, entry.entryType());
        assertEquals(Bucket.AVAILABLE, entry.bucket());
        assertEquals(Money.of("500.00"), entry.amount());
        assertNotNull(entry.reference());
        assertEquals(Money.of("500.00"), fixture.service.getBalance(wallet).available());
    }

    @Test
    void declinedCardChangesNothing() {
        assertApiError(422, "CARD_DECLINED", () -> fixture.service.topUp(
                new TopUpCommand(wallet, Money.of("500.00"), TopUpSource.CARD, "4000000000000002", null, "sara")));

        assertEquals(Money.ZERO, fixture.service.getBalance(wallet).available());
        assertTrue(fixture.service.getHistory(wallet, 0, 10).isEmpty());
    }

    @Test
    void cashTopUpRecordsTheAgent() {
        UUID agent = UUID.randomUUID();
        LedgerEntryView entry = fixture.service.topUp(
                new TopUpCommand(wallet, Money.of("200.00"), TopUpSource.AGENT_CASH, null, agent, "agent7"));

        assertEquals(Money.of("200.00"), fixture.service.getBalance(wallet).available());
        assertEquals("AGENT_CASH", fixture.store.history(wallet, 0, 1).get(0).topUpSource());
        assertEquals(agent, fixture.store.history(wallet, 0, 1).get(0).agentId());
        assertNotNull(entry.reference());
    }

    @Test
    void invalidTopUpsAreRejected() {
        assertApiError(400, "INVALID_AMOUNT", () -> fixture.service.topUp(
                new TopUpCommand(wallet, Money.ZERO, TopUpSource.CARD, "4111111111111111", null, "sara")));
        assertApiError(400, "INVALID_AMOUNT", () -> fixture.service.topUp(
                new TopUpCommand(wallet, Money.of("-5.00"), TopUpSource.CARD, "4111111111111111", null, "sara")));
        assertApiError(400, "INVALID_SOURCE", () -> fixture.service.topUp(
                new TopUpCommand(wallet, Money.of("5.00"), null, null, null, "sara")));
        assertApiError(400, "AGENT_REQUIRED", () -> fixture.service.topUp(
                new TopUpCommand(wallet, Money.of("5.00"), TopUpSource.AGENT_CASH, null, null, "sara")));
        assertApiError(400, "INVALID_CARD", () -> fixture.service.topUp(
                new TopUpCommand(wallet, Money.of("5.00"), TopUpSource.CARD, "12", null, "sara")));
        assertApiError(404, "WALLET_NOT_FOUND", () -> fixture.service.topUp(
                new TopUpCommand(UUID.randomUUID(), Money.of("5.00"), TopUpSource.CARD, "4111111111111111", null,
                        "sara")));
        assertApiError(409, "SYSTEM_WALLET", () -> fixture.service.topUp(
                new TopUpCommand(WalletService.FEE_INCOME_WALLET_ID, Money.of("5.00"), TopUpSource.CARD,
                        "4111111111111111", null, "sara")));
    }

    @Test
    void historyShowsNewestFirstAndIsPaged() {
        for (int i = 1; i <= 3; i++) {
            fixture.clock.advance(Duration.ofMinutes(1));
            fixture.service.topUp(new TopUpCommand(wallet, Money.of((i * 10) + ".00"), TopUpSource.CARD,
                    "4111111111111111", null, "sara"));
        }

        List<LedgerEntryView> firstPage = fixture.service.getHistory(wallet, 0, 2);
        List<LedgerEntryView> secondPage = fixture.service.getHistory(wallet, 1, 2);

        assertEquals(2, firstPage.size());
        assertEquals(Money.of("30.00"), firstPage.get(0).amount());
        assertEquals(Money.of("20.00"), firstPage.get(1).amount());
        assertEquals(1, secondPage.size());
        assertEquals(Money.of("10.00"), secondPage.get(0).amount());
        assertApiError(400, "INVALID_PAGE", () -> fixture.service.getHistory(wallet, -1, 10));
        assertApiError(400, "INVALID_PAGE", () -> fixture.service.getHistory(wallet, 0, 101));
    }

    @Test
    void creditAddsFeeIncomeToTheSystemWallet() {
        fixture.service.credit(WalletService.FEE_INCOME_WALLET_ID, Money.of("1.50"), EntryType.FEE_INCOME,
                UUID.randomUUID(), "Service fee", "payment-service");

        assertEquals(Money.of("1.50"), fixture.service.getBalance(WalletService.FEE_INCOME_WALLET_ID).available());
    }

    @Test
    void creditOnlyAcceptsFeeCommissionAndRefund() {
        assertApiError(400, "INVALID_ENTRY_TYPE", () -> fixture.service.credit(wallet, Money.of("5.00"),
                EntryType.TOPUP, null, "x", "test"));
        assertApiError(400, "INVALID_ENTRY_TYPE", () -> fixture.service.credit(wallet, Money.of("5.00"),
                EntryType.HOLD, null, "x", "test"));
        assertApiError(400, "INVALID_AMOUNT", () -> fixture.service.credit(wallet, Money.ZERO,
                EntryType.REFUND, null, "x", "test"));
    }

    @Test
    void everyLedgerEntryHasAnAuditRecord() {
        fixture.service.topUp(new TopUpCommand(wallet, Money.of("100.00"), TopUpSource.CARD, "4111111111111111", null,
                "sara"));
        fixture.service.credit(wallet, Money.of("2.00"), EntryType.REFUND, null, "Refund", "support1");

        List<LedgerEntryView> history = fixture.service.getHistory(wallet, 0, 10);
        assertEquals(2, history.size());
        for (LedgerEntryView entry : history) {
            boolean audited = fixture.audit.entries().stream().anyMatch(a -> a.entityType().equals("ledger_entry")
                    && a.entityId().equals(String.valueOf(entry.id())));
            assertTrue(audited, "ledger entry " + entry.id() + " has no audit record");
        }
    }
}
