package com.paylink.accounts.application;

import com.paylink.accounts.api.BlockSource;
import com.paylink.accounts.api.VerificationLevel;
import com.paylink.accounts.api.VerificationStatus;
import com.paylink.accounts.domain.Account;
import com.paylink.accounts.domain.AccountBlock;
import com.paylink.accounts.domain.VerificationRequest;
import com.paylink.accounts.domain.Wallet;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Storage needed by the account service. */
public interface AccountStore {

    /** Runs the work in one database transaction, so a change and its audit record are saved together. */
    <T> T inTransaction(Supplier<T> work);

    /** Saves the account and its wallet together. Throws a 409 ApiException when the phone is already used. */
    void insertAccountWithWallet(Account account, Wallet wallet);

    Optional<Account> findAccount(UUID accountId);

    Optional<Account> findByPhone(String phone);

    Optional<Wallet> findWalletOfAccount(UUID accountId);

    void updateVerificationLevel(UUID accountId, VerificationLevel level);

    VerificationRequest insertVerificationRequest(UUID accountId, Instant requestedAt);

    Optional<VerificationRequest> findVerificationRequest(long requestId);

    Optional<VerificationRequest> findPendingRequest(UUID accountId);

    List<VerificationRequest> listVerificationRequests(VerificationStatus status);

    VerificationRequest decideVerificationRequest(long requestId, VerificationStatus status, Long staffUserId,
                                                  Instant decidedAt);

    AccountBlock insertBlock(UUID accountId, BlockSource source, String reason, Instant blockedAt, Instant until);

    List<AccountBlock> listBlocks(UUID accountId);

    /** Ends all active blocks of the account at the given time and returns how many were ended. */
    int endActiveBlocks(UUID accountId, Long staffUserId, Instant now);
}
