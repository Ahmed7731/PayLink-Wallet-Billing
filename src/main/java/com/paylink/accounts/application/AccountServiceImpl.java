package com.paylink.accounts.application;

import com.paylink.accounts.api.AccountBlockView;
import com.paylink.accounts.api.AccountService;
import com.paylink.accounts.api.AccountType;
import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.BlockSource;
import com.paylink.accounts.api.RegisterCommand;
import com.paylink.accounts.api.VerificationLevel;
import com.paylink.accounts.api.VerificationRequestView;
import com.paylink.accounts.api.VerificationStatus;
import com.paylink.accounts.api.WalletType;
import com.paylink.accounts.domain.Account;
import com.paylink.accounts.domain.AccountBlock;
import com.paylink.accounts.domain.VerificationRequest;
import com.paylink.accounts.domain.Wallet;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.paylink.common.audit.AuditRecorder;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The account rules: registration, verification levels and blocks. No Spring code, so it is easy to test.
 */
public class AccountServiceImpl implements AccountService {

    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9]{10,15}$");

    private final AccountStore store;
    private final AuditRecorder audit;
    private final Clock clock;

    public AccountServiceImpl(AccountStore store, AuditRecorder audit, Clock clock) {
        this.store = store;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public AccountView registerCustomer(RegisterCommand command) {
        return register(command, AccountType.CUSTOMER);
    }

    @Override
    public AccountView registerAgent(RegisterCommand command) {
        if (command.shopName() == null || command.shopName().isBlank()) {
            throw ApiException.badRequest("SHOP_NAME_REQUIRED", "An agent needs a shop name");
        }
        return register(command, AccountType.AGENT);
    }

    private AccountView register(RegisterCommand command, AccountType type) {
        validate(command);
        if (store.findByPhone(command.phone()).isPresent()) {
            throw ApiException.conflict("PHONE_ALREADY_USED", "This phone number is already registered");
        }
        Account account = new Account(UUID.randomUUID(), type, command.name().trim(), command.phone(),
                command.email(), PasswordHasher.hash(command.password()),
                type == AccountType.CUSTOMER ? VerificationLevel.BASIC : null,
                type == AccountType.AGENT ? command.shopName().trim() : null, clock.instant());
        Wallet wallet = new Wallet(UUID.randomUUID(), account.id(),
                type == AccountType.CUSTOMER ? WalletType.CUSTOMER : WalletType.AGENT, Money.CURRENCY);
        store.inTransaction(() -> {
            store.insertAccountWithWallet(account, wallet);
            audit.record("API", "self-registration", "REGISTER_ACCOUNT", "account", account.id().toString(),
                    "New " + type);
            return null;
        });
        return toView(account, wallet.id());
    }

    @Override
    public AccountView getAccount(UUID accountId) {
        Account account = requireAccount(accountId);
        UUID walletId = store.findWalletOfAccount(accountId).map(Wallet::id).orElse(null);
        return toView(account, walletId);
    }

    @Override
    public VerificationRequestView requestVerification(UUID accountId) {
        Account account = requireAccount(accountId);
        if (account.type() != AccountType.CUSTOMER) {
            throw ApiException.conflict("NOT_A_CUSTOMER", "Only customers have a verification level");
        }
        if (account.verificationLevel() == VerificationLevel.VERIFIED) {
            throw ApiException.conflict("ALREADY_VERIFIED", "This account is already verified");
        }
        if (store.findPendingRequest(accountId).isPresent()) {
            throw ApiException.conflict("REQUEST_PENDING", "A verification request is already waiting for a decision");
        }
        return store.inTransaction(() -> {
            VerificationRequest request = store.insertVerificationRequest(accountId, clock.instant());
            audit.record("API", accountId.toString(), "REQUEST_VERIFICATION", "verification_request",
                    String.valueOf(request.id()), "Customer asked to become verified");
            return toView(request);
        });
    }

    @Override
    public List<VerificationRequestView> listVerificationRequests(VerificationStatus status) {
        return store.listVerificationRequests(status).stream().map(AccountServiceImpl::toView).toList();
    }

    @Override
    public VerificationRequestView approveVerification(long requestId, Long staffUserId, String actor) {
        return decide(requestId, VerificationStatus.APPROVED, staffUserId, actor);
    }

    @Override
    public VerificationRequestView rejectVerification(long requestId, Long staffUserId, String actor) {
        return decide(requestId, VerificationStatus.REJECTED, staffUserId, actor);
    }

    private VerificationRequestView decide(long requestId, VerificationStatus status, Long staffUserId,
                                           String actor) {
        VerificationRequest request = store.findVerificationRequest(requestId).orElseThrow(
                () -> ApiException.notFound("REQUEST_NOT_FOUND", "Verification request " + requestId + " not found"));
        if (request.status() != VerificationStatus.PENDING) {
            throw ApiException.conflict("REQUEST_ALREADY_DECIDED", "This request was already " + request.status());
        }
        return store.inTransaction(() -> {
            VerificationRequest decided = store.decideVerificationRequest(requestId, status, staffUserId,
                    clock.instant());
            if (status == VerificationStatus.APPROVED) {
                store.updateVerificationLevel(request.accountId(), VerificationLevel.VERIFIED);
            }
            audit.record("STAFF", actor, "VERIFICATION_" + status, "verification_request",
                    String.valueOf(requestId), "Admin decision");
            return toView(decided);
        });
    }

    @Override
    public boolean isBlocked(UUID accountId) {
        Instant now = clock.instant();
        return store.listBlocks(accountId).stream().anyMatch(block -> block.isActiveAt(now));
    }

    @Override
    public AccountBlockView blockAccount(UUID accountId, BlockSource source, String reason, Instant until,
                                         String actor) {
        requireAccount(accountId);
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest("REASON_REQUIRED", "A reason is required to block an account");
        }
        Instant now = clock.instant();
        if (until != null && !until.isAfter(now)) {
            throw ApiException.badRequest("INVALID_END_TIME", "The end of the block must be in the future");
        }
        return store.inTransaction(() -> {
            AccountBlock block = store.insertBlock(accountId, source, reason, now, until);
            audit.record("STAFF", actor, "BLOCK_ACCOUNT", "account_block", String.valueOf(block.id()), reason);
            return toView(block, now);
        });
    }

    @Override
    public void unblockAccount(UUID accountId, Long staffUserId, String reason, String actor) {
        requireAccount(accountId);
        Instant now = clock.instant();
        store.inTransaction(() -> {
            int ended = store.endActiveBlocks(accountId, staffUserId, now);
            if (ended == 0) {
                throw ApiException.conflict("ACCOUNT_NOT_BLOCKED", "This account has no active block");
            }
            audit.record("STAFF", actor, "UNBLOCK_ACCOUNT", "account", accountId.toString(),
                    reason == null || reason.isBlank() ? "Unblocked by support" : reason);
            return null;
        });
    }

    @Override
    public List<AccountBlockView> listBlocks(UUID accountId) {
        requireAccount(accountId);
        Instant now = clock.instant();
        return store.listBlocks(accountId).stream().map(block -> toView(block, now)).toList();
    }

    private Account requireAccount(UUID accountId) {
        return store.findAccount(accountId).orElseThrow(
                () -> ApiException.notFound("ACCOUNT_NOT_FOUND", "Account " + accountId + " does not exist"));
    }

    private static void validate(RegisterCommand command) {
        if (command.name() == null || command.name().isBlank()) {
            throw ApiException.badRequest("NAME_REQUIRED", "The name is required");
        }
        if (command.phone() == null || !PHONE.matcher(command.phone()).matches()) {
            throw ApiException.badRequest("INVALID_PHONE", "The phone number must have 10 to 15 digits");
        }
        if (command.email() != null && !command.email().isBlank() && !command.email().contains("@")) {
            throw ApiException.badRequest("INVALID_EMAIL", "The email address is not valid");
        }
        if (command.password() == null || command.password().length() < 8) {
            throw ApiException.badRequest("WEAK_PASSWORD", "The password must have at least 8 characters");
        }
    }

    private AccountView toView(Account account, UUID walletId) {
        return new AccountView(account.id(), account.type(), account.name(), account.phone(), account.email(),
                account.verificationLevel(), account.shopName(), walletId, isBlocked(account.id()),
                account.createdAt());
    }

    private static VerificationRequestView toView(VerificationRequest request) {
        return new VerificationRequestView(request.id(), request.accountId(), request.status(),
                request.requestedAt(), request.decidedAt());
    }

    private static AccountBlockView toView(AccountBlock block, Instant now) {
        return new AccountBlockView(block.id(), block.accountId(), block.source(), block.reason(),
                block.blockedAt(), block.blockedUntil(), block.isActiveAt(now));
    }
}
