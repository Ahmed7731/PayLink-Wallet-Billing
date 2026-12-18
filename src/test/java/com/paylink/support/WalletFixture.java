package com.paylink.support;

import com.paylink.accounts.api.TopUpCommand;
import com.paylink.accounts.api.TopUpSource;
import com.paylink.accounts.api.WalletService;
import com.paylink.accounts.api.WalletType;
import com.paylink.accounts.application.WalletServiceImpl;
import com.paylink.accounts.domain.Wallet;
import com.paylink.accounts.infrastructure.SimulatedCardGateway;
import com.paylink.accounts.infrastructure.memory.InMemoryWalletStore;
import com.paylink.common.Money;
import com.paylink.common.audit.InMemoryAuditRecorder;
import java.time.Instant;
import java.util.UUID;

/**
 * A wallet service on in-memory storage, with helpers to create wallets that already contain money.
 * Other modules can use it to test against a real WalletService without a database.
 */
public class WalletFixture {

    public final InMemoryWalletStore store = new InMemoryWalletStore();
    public final InMemoryAuditRecorder audit = new InMemoryAuditRecorder();
    public final MutableClock clock = new MutableClock(Instant.parse("2026-12-10T10:00:00Z"));
    public final WalletServiceImpl service = new WalletServiceImpl(store, audit, new SimulatedCardGateway(), clock);

    public WalletFixture() {
        store.addWallet(new Wallet(WalletService.FEE_INCOME_WALLET_ID, null, WalletType.SYSTEM, "EGP"));
        store.addWallet(new Wallet(WalletService.BILLER_PAYABLE_WALLET_ID, null, WalletType.SYSTEM, "EGP"));
    }

    /** Creates a customer wallet and tops it up with the given amount (if it is not zero). */
    public UUID walletWithBalance(String amount) {
        UUID walletId = UUID.randomUUID();
        store.addWallet(new Wallet(walletId, UUID.randomUUID(), WalletType.CUSTOMER, "EGP"));
        if (!Money.of(amount).isZero()) {
            service.topUp(new TopUpCommand(walletId, Money.of(amount), TopUpSource.CARD, "4111111111111111", null,
                    "test"));
        }
        return walletId;
    }
}
