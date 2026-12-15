package com.paylink.accounts.infrastructure.memory;

import com.paylink.accounts.api.BlockSource;
import com.paylink.accounts.api.VerificationLevel;
import com.paylink.accounts.api.VerificationStatus;
import com.paylink.accounts.application.AccountStore;
import com.paylink.accounts.domain.Account;
import com.paylink.accounts.domain.AccountBlock;
import com.paylink.accounts.domain.VerificationRequest;
import com.paylink.accounts.domain.Wallet;
import com.paylink.common.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Keeps accounts in memory. For unit tests: it is not a Spring bean.
 */
public class InMemoryAccountStore implements AccountStore {

    private final Map<UUID, Account> accounts = new ConcurrentHashMap<>();
    private final Map<UUID, Wallet> walletsByAccount = new ConcurrentHashMap<>();
    private final Map<Long, VerificationRequest> requests = new ConcurrentHashMap<>();
    private final List<AccountBlock> blocks = new ArrayList<>();
    private final AtomicLong nextId = new AtomicLong(1);
    private final ReentrantLock lock = new ReentrantLock();

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void insertAccountWithWallet(Account account, Wallet wallet) {
        if (findByPhone(account.phone()).isPresent()) {
            throw ApiException.conflict("PHONE_ALREADY_USED", "This phone number is already registered");
        }
        accounts.put(account.id(), account);
        walletsByAccount.put(account.id(), wallet);
    }

    @Override
    public Optional<Account> findAccount(UUID accountId) {
        return Optional.ofNullable(accounts.get(accountId));
    }

    @Override
    public Optional<Account> findByPhone(String phone) {
        return accounts.values().stream().filter(a -> a.phone().equals(phone)).findFirst();
    }

    @Override
    public Optional<Wallet> findWalletOfAccount(UUID accountId) {
        return Optional.ofNullable(walletsByAccount.get(accountId));
    }

    @Override
    public void updateVerificationLevel(UUID accountId, VerificationLevel level) {
        accounts.computeIfPresent(accountId, (id, account) -> account.withVerificationLevel(level));
    }

    @Override
    public VerificationRequest insertVerificationRequest(UUID accountId, Instant requestedAt) {
        VerificationRequest request = new VerificationRequest(nextId.getAndIncrement(), accountId,
                VerificationStatus.PENDING, null, requestedAt, null);
        requests.put(request.id(), request);
        return request;
    }

    @Override
    public Optional<VerificationRequest> findVerificationRequest(long requestId) {
        return Optional.ofNullable(requests.get(requestId));
    }

    @Override
    public Optional<VerificationRequest> findPendingRequest(UUID accountId) {
        return requests.values().stream()
                .filter(r -> r.accountId().equals(accountId) && r.status() == VerificationStatus.PENDING)
                .findFirst();
    }

    @Override
    public List<VerificationRequest> listVerificationRequests(VerificationStatus status) {
        return requests.values().stream()
                .filter(r -> status == null || r.status() == status)
                .sorted((a, b) -> Long.compare(a.id(), b.id()))
                .toList();
    }

    @Override
    public VerificationRequest decideVerificationRequest(long requestId, VerificationStatus status,
                                                         Long staffUserId, Instant decidedAt) {
        VerificationRequest old = requests.get(requestId);
        VerificationRequest decided = new VerificationRequest(old.id(), old.accountId(), status, staffUserId,
                old.requestedAt(), decidedAt);
        requests.put(requestId, decided);
        return decided;
    }

    @Override
    public AccountBlock insertBlock(UUID accountId, BlockSource source, String reason, Instant blockedAt,
                                    Instant until) {
        AccountBlock block = new AccountBlock(nextId.getAndIncrement(), accountId, source, reason, blockedAt,
                until, null);
        synchronized (blocks) {
            blocks.add(block);
        }
        return block;
    }

    @Override
    public List<AccountBlock> listBlocks(UUID accountId) {
        synchronized (blocks) {
            return blocks.stream().filter(b -> b.accountId().equals(accountId)).toList();
        }
    }

    @Override
    public int endActiveBlocks(UUID accountId, Long staffUserId, Instant now) {
        int ended = 0;
        synchronized (blocks) {
            for (int i = 0; i < blocks.size(); i++) {
                AccountBlock block = blocks.get(i);
                if (block.accountId().equals(accountId) && block.isActiveAt(now)) {
                    blocks.set(i, new AccountBlock(block.id(), block.accountId(), block.source(), block.reason(),
                            block.blockedAt(), now, staffUserId));
                    ended++;
                }
            }
        }
        return ended;
    }
}
