package com.paylink.accounts.api;

import com.paylink.common.Money;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Public interface of the wallet. Every balance change is a ledger entry written together with its audit record
 * in one database transaction. Balances are computed from the ledger and can never be set directly.
 *
 * Money moves between two buckets of a wallet:
 * HOLD moves it from AVAILABLE to HELD, RELEASE moves it back, CHARGE removes it from HELD.
 * Calling reserve, capture or release twice for the same payment has the same effect as calling it once.
 */
public interface WalletService {

    /** The wallet of PayLink itself that receives the service fees. */
    UUID FEE_INCOME_WALLET_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    /** Principal owed to billers on completed payments. */
    UUID BILLER_PAYABLE_WALLET_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    WalletBalance getBalance(UUID walletId);

    /** Newest entries first. Pages start at 0. */
    List<LedgerEntryView> getHistory(UUID walletId, int page, int size);

    /** Adds money to the available balance (FR-4). */
    LedgerEntryView topUp(TopUpCommand command);

    /**
     * Moves the amount from available to held for one payment. Throws InsufficientFundsException when the
     * available balance is lower, so the balance can never become negative.
     */
    HoldView reserve(UUID walletId, UUID paymentId, Money amount, String actor);

    /** The payment completed: the held money is spent (a CHARGE entry). */
    void capture(UUID paymentId, String actor);

    /** The payment failed: the held money goes back to available (a RELEASE entry). */
    void release(UUID paymentId, String actor, String reason);

    /**
     * Adds money to the available balance for a reason other than a top-up: FEE_INCOME, COMMISSION or REFUND.
     */
    LedgerEntryView credit(UUID walletId, Money amount, EntryType type, UUID paymentId, String reason, String actor);

    /**
     * Runs the work while holding the lock of the wallet, inside one transaction. Use it to do a check and a
     * reserve as one step, for example the fraud check and the hold of one payment. The lock can be taken again
     * by the same caller.
     */
    <T> T runLocked(UUID walletId, Supplier<T> work);
}
