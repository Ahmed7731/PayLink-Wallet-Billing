package com.paylink.accounts.infrastructure;

import com.paylink.accounts.api.AccountType;
import com.paylink.accounts.api.BlockSource;
import com.paylink.accounts.api.VerificationLevel;
import com.paylink.accounts.api.VerificationStatus;
import com.paylink.accounts.api.WalletType;
import com.paylink.accounts.application.AccountStore;
import com.paylink.accounts.domain.Account;
import com.paylink.accounts.domain.AccountBlock;
import com.paylink.accounts.domain.VerificationRequest;
import com.paylink.accounts.domain.Wallet;
import com.paylink.common.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Account storage in PostgreSQL (tables account, wallet, verification_request and account_block).
 */
@Repository
public class JdbcAccountStore implements AccountStore {

    private static final String ACCOUNT_COLUMNS =
            "id, account_type, name, phone, email, password_hash, verification_level, shop_name, created_at";
    private static final String REQUEST_COLUMNS = "id, account_id, status, decided_by, requested_at, decided_at";
    private static final String BLOCK_COLUMNS =
            "id, account_id, source, reason, blocked_at, blocked_until, unblocked_by";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public JdbcAccountStore(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return tx.execute(status -> work.get());
    }

    @Override
    public void insertAccountWithWallet(Account a, Wallet w) {
        inTransaction(() -> {
            try {
                jdbc.update("INSERT INTO account (" + ACCOUNT_COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        a.id(), a.type().name(), a.name(), a.phone(), a.email(), a.passwordHash(),
                        a.verificationLevel() == null ? null : a.verificationLevel().name(), a.shopName(),
                        Timestamp.from(a.createdAt()));
            } catch (DuplicateKeyException e) {
                throw ApiException.conflict("PHONE_ALREADY_USED", "This phone number is already registered");
            }
            jdbc.update("INSERT INTO wallet (id, account_id, wallet_type, currency) VALUES (?, ?, ?, ?)",
                    w.id(), w.accountId(), w.type().name(), w.currency());
            return null;
        });
    }

    @Override
    public Optional<Account> findAccount(UUID accountId) {
        return jdbc.query("SELECT " + ACCOUNT_COLUMNS + " FROM account WHERE id = ?",
                (rs, rowNum) -> mapAccount(rs), accountId).stream().findFirst();
    }

    @Override
    public Optional<Account> findByPhone(String phone) {
        return jdbc.query("SELECT " + ACCOUNT_COLUMNS + " FROM account WHERE phone = ?",
                (rs, rowNum) -> mapAccount(rs), phone).stream().findFirst();
    }

    private static Account mapAccount(ResultSet rs) throws SQLException {
        String level = rs.getString("verification_level");
        return new Account(rs.getObject("id", UUID.class), AccountType.valueOf(rs.getString("account_type")),
                rs.getString("name"), rs.getString("phone"), rs.getString("email"), rs.getString("password_hash"),
                level == null ? null : VerificationLevel.valueOf(level), rs.getString("shop_name"),
                rs.getTimestamp("created_at").toInstant());
    }

    @Override
    public Optional<Wallet> findWalletOfAccount(UUID accountId) {
        return jdbc.query("SELECT id, account_id, wallet_type, currency FROM wallet WHERE account_id = ?",
                (rs, rowNum) -> new Wallet(rs.getObject("id", UUID.class), rs.getObject("account_id", UUID.class),
                        WalletType.valueOf(rs.getString("wallet_type")), rs.getString("currency")),
                accountId).stream().findFirst();
    }

    @Override
    public void updateVerificationLevel(UUID accountId, VerificationLevel level) {
        jdbc.update("UPDATE account SET verification_level = ? WHERE id = ?", level.name(), accountId);
    }

    @Override
    public VerificationRequest insertVerificationRequest(UUID accountId, Instant requestedAt) {
        Long id = jdbc.queryForObject("INSERT INTO verification_request (account_id, status, requested_at)"
                + " VALUES (?, ?, ?) RETURNING id", Long.class, accountId, VerificationStatus.PENDING.name(),
                Timestamp.from(requestedAt));
        return new VerificationRequest(id, accountId, VerificationStatus.PENDING, null, requestedAt, null);
    }

    @Override
    public Optional<VerificationRequest> findVerificationRequest(long requestId) {
        return jdbc.query("SELECT " + REQUEST_COLUMNS + " FROM verification_request WHERE id = ?",
                (rs, rowNum) -> mapRequest(rs), requestId).stream().findFirst();
    }

    @Override
    public Optional<VerificationRequest> findPendingRequest(UUID accountId) {
        return jdbc.query("SELECT " + REQUEST_COLUMNS + " FROM verification_request"
                + " WHERE account_id = ? AND status = 'PENDING'", (rs, rowNum) -> mapRequest(rs),
                accountId).stream().findFirst();
    }

    @Override
    public List<VerificationRequest> listVerificationRequests(VerificationStatus status) {
        if (status == null) {
            return jdbc.query("SELECT " + REQUEST_COLUMNS + " FROM verification_request ORDER BY id",
                    (rs, rowNum) -> mapRequest(rs));
        }
        return jdbc.query("SELECT " + REQUEST_COLUMNS + " FROM verification_request WHERE status = ? ORDER BY id",
                (rs, rowNum) -> mapRequest(rs), status.name());
    }

    @Override
    public VerificationRequest decideVerificationRequest(long requestId, VerificationStatus status, Long staffUserId,
                                                         Instant decidedAt) {
        jdbc.update("UPDATE verification_request SET status = ?, decided_by = ?, decided_at = ? WHERE id = ?",
                status.name(), staffUserId, Timestamp.from(decidedAt), requestId);
        return findVerificationRequest(requestId).orElseThrow();
    }

    private static VerificationRequest mapRequest(ResultSet rs) throws SQLException {
        long decidedBy = rs.getLong("decided_by");
        boolean noStaff = rs.wasNull();
        Timestamp decidedAt = rs.getTimestamp("decided_at");
        return new VerificationRequest(rs.getLong("id"), rs.getObject("account_id", UUID.class),
                VerificationStatus.valueOf(rs.getString("status")), noStaff ? null : decidedBy,
                rs.getTimestamp("requested_at").toInstant(), decidedAt == null ? null : decidedAt.toInstant());
    }

    @Override
    public AccountBlock insertBlock(UUID accountId, BlockSource source, String reason, Instant blockedAt,
                                    Instant until) {
        Timestamp end = until == null ? null : Timestamp.from(until);
        Long id = jdbc.queryForObject("INSERT INTO account_block (account_id, source, reason, blocked_at,"
                + " blocked_until) VALUES (?, ?, ?, ?, ?) RETURNING id", Long.class, accountId, source.name(),
                reason, Timestamp.from(blockedAt), end);
        return new AccountBlock(id, accountId, source, reason, blockedAt, until, null);
    }

    @Override
    public List<AccountBlock> listBlocks(UUID accountId) {
        return jdbc.query("SELECT " + BLOCK_COLUMNS + " FROM account_block WHERE account_id = ? ORDER BY id",
                (rs, rowNum) -> {
                    Timestamp until = rs.getTimestamp("blocked_until");
                    long unblockedBy = rs.getLong("unblocked_by");
                    boolean noStaff = rs.wasNull();
                    return new AccountBlock(rs.getLong("id"), rs.getObject("account_id", UUID.class),
                            BlockSource.valueOf(rs.getString("source")), rs.getString("reason"),
                            rs.getTimestamp("blocked_at").toInstant(), until == null ? null : until.toInstant(),
                            noStaff ? null : unblockedBy);
                }, accountId);
    }

    @Override
    public int endActiveBlocks(UUID accountId, Long staffUserId, Instant now) {
        Timestamp ts = Timestamp.from(now);
        return jdbc.update("UPDATE account_block SET blocked_until = ?, unblocked_by = ?"
                + " WHERE account_id = ? AND (blocked_until IS NULL OR blocked_until > ?)",
                ts, staffUserId, accountId, ts);
    }
}
