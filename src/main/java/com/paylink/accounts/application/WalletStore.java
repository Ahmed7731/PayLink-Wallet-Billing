package com.paylink.accounts.application;

import com.paylink.accounts.api.HoldStatus;
import com.paylink.accounts.domain.Balances;
import com.paylink.accounts.domain.Hold;
import com.paylink.accounts.domain.LedgerEntry;
import com.paylink.accounts.domain.NewLedgerEntry;
import com.paylink.accounts.domain.Wallet;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Storage needed by the wallet service. The database version locks the wallet row, the in-memory version
 * locks the wallet in Java, so only one change at a time can run for the same wallet.
 */
public interface WalletStore {

    /** Runs the work in one transaction while holding the lock of the wallet. Calls can be nested. */
    <T> T inLockedWallet(UUID walletId, Supplier<T> work);

    Optional<Wallet> findWallet(UUID walletId);

    /** Both balances, computed from the ledger in one query so they always match each other. */
    Balances balances(UUID walletId);

    LedgerEntry appendEntry(NewLedgerEntry entry);

    List<LedgerEntry> history(UUID walletId, int page, int size);

    Optional<Hold> findHoldByPayment(UUID paymentId);

    Hold insertHold(Hold hold);

    Hold updateHold(UUID holdId, HoldStatus status, Instant releasedAt);
}
