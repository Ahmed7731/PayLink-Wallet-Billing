package com.paylink.accounts.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public interface for customers, agents, verification levels and account blocks.
 * Registering an account also creates its wallet.
 */
public interface AccountService {

    AccountView registerCustomer(RegisterCommand command);

    AccountView registerAgent(RegisterCommand command);

    AccountView getAccount(UUID accountId);

    VerificationRequestView requestVerification(UUID accountId);

    List<VerificationRequestView> listVerificationRequests(VerificationStatus status);

    /** Approving raises the account to VERIFIED. staffUserId may be null when it is not known. */
    VerificationRequestView approveVerification(long requestId, Long staffUserId, String actor);

    VerificationRequestView rejectVerification(long requestId, Long staffUserId, String actor);

    /** True when the account has a block that has not ended (FR-21, FR-19). */
    boolean isBlocked(UUID accountId);

    /** Blocks the account. A null end time means: until support unblocks it. */
    AccountBlockView blockAccount(UUID accountId, BlockSource source, String reason, Instant until, String actor);

    /** Ends every active block of the account now. */
    void unblockAccount(UUID accountId, Long staffUserId, String reason, String actor);

    List<AccountBlockView> listBlocks(UUID accountId);
}
