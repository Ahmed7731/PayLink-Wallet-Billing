package com.paylink.accounts.infrastructure;

import com.paylink.accounts.api.Bucket;
import com.paylink.accounts.api.EntryType;
import com.paylink.accounts.api.HoldStatus;
import com.paylink.accounts.application.WalletStore;
import com.paylink.accounts.domain.Balances;
import com.paylink.accounts.domain.Hold;
import com.paylink.accounts.domain.LedgerEntry;
import com.paylink.accounts.domain.NewLedgerEntry;
import com.paylink.accounts.domain.Wallet;
import com.paylink.accounts.api.WalletType;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Wallet storage in PostgreSQL. The wallet row is locked with SELECT ... FOR UPDATE, so two changes to the same
 * wallet run one after the other. A transaction that already exists (for example the payment transaction)
 * is joined, not replaced.
 */
@Repository
public class JdbcWalletStore implements WalletStore {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public JdbcWalletStore(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public <T> T inLockedWallet(UUID walletId, Supplier<T> work) {
        return tx.execute(status -> {
            List<UUID> locked = jdbc.query("SELECT id FROM wallet WHERE id = ? FOR UPDATE",
                    (rs, rowNum) -> rs.getObject(1, UUID.class), walletId);
            if (locked.isEmpty()) {
                throw ApiException.notFound("WALLET_NOT_FOUND", "Wallet " + walletId + " does not exist");
            }
            return work.get();
        });
    }

    @Override
    public Optional<Wallet> findWallet(UUID walletId) {
        List<Wallet> wallets = jdbc.query("SELECT id, account_id, wallet_type, currency FROM wallet WHERE id = ?",
                (rs, rowNum) -> new Wallet(rs.getObject("id", UUID.class), rs.getObject("account_id", UUID.class),
                        WalletType.valueOf(rs.getString("wallet_type")), rs.getString("currency")), walletId);
        return wallets.stream().findFirst();
    }

    @Override
    public Balances balances(UUID walletId) {
        List<Object[]> rows = jdbc.query(
                "SELECT bucket, COALESCE(SUM(amount), 0) FROM ledger_entry WHERE wallet_id = ? GROUP BY bucket",
                (rs, rowNum) -> new Object[] {rs.getString(1), rs.getBigDecimal(2)}, walletId);
        Money available = Money.ZERO;
        Money held = Money.ZERO;
        for (Object[] row : rows) {
            Money sum = Money.of((BigDecimal) row[1]);
            if (Bucket.valueOf((String) row[0]) == Bucket.AVAILABLE) {
                available = sum;
            } else {
                held = sum;
            }
        }
        return new Balances(available, held);
    }

    @Override
    public LedgerEntry appendEntry(NewLedgerEntry e) {
        Long id = jdbc.queryForObject(
                "INSERT INTO ledger_entry (wallet_id, payment_id, agent_id, bucket, entry_type, amount, reason,"
                        + " reference, top_up_source, created_by, created_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class, e.walletId(), e.paymentId(), e.agentId(), e.bucket().name(), e.entryType().name(),
                e.amount().amount(), e.reason(), e.reference(), e.topUpSource(), e.createdBy(),
                Timestamp.from(e.createdAt()));
        return new LedgerEntry(id, e.walletId(), e.paymentId(), e.agentId(), e.bucket(), e.entryType(), e.amount(),
                e.reason(), e.reference(), e.topUpSource(), e.createdBy(), e.createdAt());
    }

    @Override
    public List<LedgerEntry> history(UUID walletId, int page, int size) {
        return jdbc.query("SELECT id, wallet_id, payment_id, agent_id, bucket, entry_type, amount, reason, reference,"
                + " top_up_source, created_by, created_at FROM ledger_entry WHERE wallet_id = ?"
                + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> mapEntry(rs), walletId, size, (long) page * size);
    }

    private static LedgerEntry mapEntry(ResultSet rs) throws SQLException {
        return new LedgerEntry(rs.getLong("id"), rs.getObject("wallet_id", UUID.class),
                rs.getObject("payment_id", UUID.class), rs.getObject("agent_id", UUID.class),
                Bucket.valueOf(rs.getString("bucket")), EntryType.valueOf(rs.getString("entry_type")),
                Money.of(rs.getBigDecimal("amount")), rs.getString("reason"), rs.getString("reference"),
                rs.getString("top_up_source"), rs.getString("created_by"),
                rs.getTimestamp("created_at").toInstant());
    }

    @Override
    public Optional<Hold> findHoldByPayment(UUID paymentId) {
        List<Hold> holds = jdbc.query("SELECT id, wallet_id, payment_id, amount, status, created_at, released_at"
                + " FROM hold WHERE payment_id = ?", (rs, rowNum) -> mapHold(rs), paymentId);
        return holds.stream().findFirst();
    }

    @Override
    public Hold insertHold(Hold hold) {
        jdbc.update("INSERT INTO hold (id, wallet_id, payment_id, amount, status, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                hold.id(), hold.walletId(), hold.paymentId(), hold.amount().amount(), hold.status().name(),
                Timestamp.from(hold.createdAt()));
        return hold;
    }

    @Override
    public Hold updateHold(UUID holdId, HoldStatus status, Instant releasedAt) {
        jdbc.update("UPDATE hold SET status = ?, released_at = ? WHERE id = ?", status.name(),
                releasedAt == null ? null : Timestamp.from(releasedAt), holdId);
        return jdbc.queryForObject("SELECT id, wallet_id, payment_id, amount, status, created_at, released_at"
                + " FROM hold WHERE id = ?", (rs, rowNum) -> mapHold(rs), holdId);
    }

    private static Hold mapHold(ResultSet rs) throws SQLException {
        Timestamp released = rs.getTimestamp("released_at");
        return new Hold(rs.getObject("id", UUID.class), rs.getObject("wallet_id", UUID.class),
                rs.getObject("payment_id", UUID.class), Money.of(rs.getBigDecimal("amount")),
                HoldStatus.valueOf(rs.getString("status")), rs.getTimestamp("created_at").toInstant(),
                released == null ? null : released.toInstant());
    }
}
