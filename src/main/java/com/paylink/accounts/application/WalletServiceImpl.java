package com.paylink.accounts.application;

import com.paylink.accounts.api.Bucket;
import com.paylink.accounts.api.EntryType;
import com.paylink.accounts.api.HoldView;
import com.paylink.accounts.api.LedgerEntryView;
import com.paylink.accounts.api.TopUpCommand;
import com.paylink.accounts.api.TopUpSource;
import com.paylink.accounts.api.WalletBalance;
import com.paylink.accounts.api.WalletService;
import com.paylink.accounts.api.WalletType;
import com.paylink.accounts.domain.Balances;
import com.paylink.accounts.domain.LedgerEntry;
import com.paylink.accounts.domain.NewLedgerEntry;
import com.paylink.accounts.domain.Wallet;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.paylink.common.audit.AuditRecorder;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The wallet rules. It has no Spring code, so it can be tested without a database.
 * The balance is never stored: it is the sum of the ledger entries.
 */
public class WalletServiceImpl implements WalletService {

    private static final Set<EntryType> CREDIT_TYPES = Set.of(EntryType.FEE_INCOME, EntryType.COMMISSION,
            EntryType.REFUND);

    private final WalletStore store;
    private final AuditRecorder audit;
    private final CardGateway cards;
    private final Clock clock;

    public WalletServiceImpl(WalletStore store, AuditRecorder audit, CardGateway cards, Clock clock) {
        this.store = store;
        this.audit = audit;
        this.cards = cards;
        this.clock = clock;
    }

    @Override
    public WalletBalance getBalance(UUID walletId) {
        requireWallet(walletId);
        Balances balances = store.balances(walletId);
        return new WalletBalance(walletId, balances.available(), balances.held());
    }

    @Override
    public List<LedgerEntryView> getHistory(UUID walletId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.badRequest("INVALID_PAGE", "page must be 0 or more and size between 1 and 100");
        }
        requireWallet(walletId);
        return store.history(walletId, page, size).stream().map(WalletServiceImpl::toView).toList();
    }

    @Override
    public LedgerEntryView topUp(TopUpCommand command) {
        requirePositive(command.amount());
        if (command.source() == null) {
            throw ApiException.badRequest("INVALID_SOURCE", "The top-up source must be CARD or AGENT_CASH");
        }
        Wallet wallet = requireWallet(command.walletId());
        if (wallet.type() == WalletType.SYSTEM) {
            throw ApiException.conflict("SYSTEM_WALLET", "A system wallet cannot be topped up");
        }
        if (command.source() == TopUpSource.AGENT_CASH && command.agentId() == null) {
            throw ApiException.badRequest("AGENT_REQUIRED", "A cash top-up needs the agent who took the cash");
        }
        if (command.source() == TopUpSource.CARD) {
            cards.charge(command.cardNumber(), command.amount());
        }
        String reference = "TU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return store.inLockedWallet(command.walletId(), () -> toView(appendEntry(command.walletId(), null,
                command.agentId(), Bucket.AVAILABLE, EntryType.TOPUP, command.amount(),
                "Top-up by " + command.source(), reference, command.source().name(), command.actor())));
    }

    @Override
    public HoldView reserve(UUID walletId, UUID paymentId, Money amount, String actor) {
        throw new UnsupportedOperationException("reserve is not implemented yet");
    }

    @Override
    public void capture(UUID paymentId, String actor) {
        throw new UnsupportedOperationException("capture is not implemented yet");
    }

    @Override
    public void release(UUID paymentId, String actor, String reason) {
        throw new UnsupportedOperationException("release is not implemented yet");
    }

    @Override
    public LedgerEntryView credit(UUID walletId, Money amount, EntryType type, UUID paymentId, String reason,
                                  String actor) {
        requirePositive(amount);
        if (type == null || !CREDIT_TYPES.contains(type)) {
            throw ApiException.badRequest("INVALID_ENTRY_TYPE", "credit accepts FEE_INCOME, COMMISSION or REFUND");
        }
        requireWallet(walletId);
        return store.inLockedWallet(walletId, () -> toView(appendEntry(walletId, paymentId, null, Bucket.AVAILABLE,
                type, amount, reason, null, null, actor)));
    }

    @Override
    public <T> T runLocked(UUID walletId, Supplier<T> work) {
        requireWallet(walletId);
        return store.inLockedWallet(walletId, work);
    }

    private LedgerEntry appendEntry(UUID walletId, UUID paymentId, UUID agentId, Bucket bucket, EntryType type,
                                    Money amount, String reason, String reference, String topUpSource,
                                    String actor) {
        LedgerEntry saved = store.appendEntry(new NewLedgerEntry(walletId, paymentId, agentId, bucket, type, amount,
                reason, reference, topUpSource, actor, clock.instant()));
        audit.record("API", actor, "LEDGER_" + type, "ledger_entry", String.valueOf(saved.id()), reason);
        return saved;
    }

    private Wallet requireWallet(UUID walletId) {
        return store.findWallet(walletId).orElseThrow(
                () -> ApiException.notFound("WALLET_NOT_FOUND", "Wallet " + walletId + " does not exist"));
    }

    private static void requirePositive(Money amount) {
        if (amount == null || !amount.isPositive()) {
            throw ApiException.badRequest("INVALID_AMOUNT", "The amount must be greater than 0");
        }
    }

    private static LedgerEntryView toView(LedgerEntry e) {
        return new LedgerEntryView(e.id(), e.walletId(), e.paymentId(), e.bucket(), e.entryType(), e.amount(),
                e.reason(), e.reference(), e.createdAt());
    }
}
