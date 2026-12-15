package com.paylink.accounts.infrastructure.memory;

import com.paylink.accounts.api.Bucket;
import com.paylink.accounts.api.HoldStatus;
import com.paylink.accounts.application.WalletStore;
import com.paylink.accounts.domain.Balances;
import com.paylink.accounts.domain.Hold;
import com.paylink.accounts.domain.LedgerEntry;
import com.paylink.accounts.domain.NewLedgerEntry;
import com.paylink.accounts.domain.Wallet;
import com.paylink.common.Money;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Keeps wallets in memory. For unit tests of the wallet and of the modules that use it: it is not a Spring bean.
 * It locks one wallet at a time like the database version does.
 */
public class InMemoryWalletStore implements WalletStore {

    private final Map<UUID, Wallet> wallets = new ConcurrentHashMap<>();
    private final Map<UUID, ReentrantLock> locks = new ConcurrentHashMap<>();
    private final List<LedgerEntry> entries = new ArrayList<>();
    private final Map<UUID, Hold> holdsByPayment = new ConcurrentHashMap<>();
    private final AtomicLong nextId = new AtomicLong(1);

    public void addWallet(Wallet wallet) {
        wallets.put(wallet.id(), wallet);
    }

    @Override
    public <T> T inLockedWallet(UUID walletId, Supplier<T> work) {
        ReentrantLock lock = locks.computeIfAbsent(walletId, id -> new ReentrantLock());
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Optional<Wallet> findWallet(UUID walletId) {
        return Optional.ofNullable(wallets.get(walletId));
    }

    @Override
    public Balances balances(UUID walletId) {
        synchronized (entries) {
            return new Balances(sum(walletId, Bucket.AVAILABLE), sum(walletId, Bucket.HELD));
        }
    }

    private Money sum(UUID walletId, Bucket bucket) {
        Money total = Money.ZERO;
        for (LedgerEntry entry : entries) {
            if (entry.walletId().equals(walletId) && entry.bucket() == bucket) {
                total = total.add(entry.amount());
            }
        }
        return total;
    }

    @Override
    public LedgerEntry appendEntry(NewLedgerEntry e) {
        LedgerEntry saved = new LedgerEntry(nextId.getAndIncrement(), e.walletId(), e.paymentId(), e.agentId(),
                e.bucket(), e.entryType(), e.amount(), e.reason(), e.reference(), e.topUpSource(), e.createdBy(),
                e.createdAt());
        synchronized (entries) {
            entries.add(saved);
        }
        return saved;
    }

    @Override
    public List<LedgerEntry> history(UUID walletId, int page, int size) {
        synchronized (entries) {
            return entries.stream()
                    .filter(entry -> entry.walletId().equals(walletId))
                    .sorted(Comparator.comparing(LedgerEntry::createdAt).thenComparing(LedgerEntry::id).reversed())
                    .skip((long) page * size)
                    .limit(size)
                    .toList();
        }
    }

    @Override
    public Optional<Hold> findHoldByPayment(UUID paymentId) {
        return Optional.ofNullable(holdsByPayment.get(paymentId));
    }

    @Override
    public Hold insertHold(Hold hold) {
        holdsByPayment.put(hold.paymentId(), hold);
        return hold;
    }

    @Override
    public Hold updateHold(UUID holdId, HoldStatus status, Instant releasedAt) {
        for (Hold hold : holdsByPayment.values()) {
            if (hold.id().equals(holdId)) {
                Hold updated = new Hold(hold.id(), hold.walletId(), hold.paymentId(), hold.amount(), status,
                        hold.createdAt(), releasedAt);
                holdsByPayment.put(hold.paymentId(), updated);
                return updated;
            }
        }
        throw new IllegalStateException("Hold not found: " + holdId);
    }
}
