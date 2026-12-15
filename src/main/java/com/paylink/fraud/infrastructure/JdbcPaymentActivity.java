package com.paylink.fraud.infrastructure;

import com.paylink.common.Money;
import com.paylink.fraud.application.PaymentActivity;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Reads the payment table to answer the fraud rules. It only reads: the table belongs to the payment module
 * (see ADR 0003). The index idx_payment_account_created keeps these queries fast.
 */
@Repository
public class JdbcPaymentActivity implements PaymentActivity {

    private static final UUID NO_PAYMENT = new UUID(0L, 0L);

    private final JdbcTemplate jdbc;

    public JdbcPaymentActivity(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Money countedAmount(UUID accountId, Instant from, Instant to, UUID excludePaymentId) {
        BigDecimal sum = jdbc.queryForObject("SELECT COALESCE(SUM(bill_amount), 0) FROM payment"
                + " WHERE account_id = ? AND created_at >= ? AND created_at < ? AND id <> ?"
                + " AND status IN ('FUNDS_HELD', 'SENT_TO_BILLER', 'UNKNOWN', 'COMPLETED')",
                BigDecimal.class, accountId, Timestamp.from(from), Timestamp.from(to),
                excludePaymentId == null ? NO_PAYMENT : excludePaymentId);
        return Money.of(sum);
    }

    @Override
    public int paymentsStartedSince(UUID accountId, Instant since, UUID excludePaymentId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM payment"
                + " WHERE account_id = ? AND created_at >= ? AND id <> ?", Integer.class, accountId,
                Timestamp.from(since), excludePaymentId == null ? NO_PAYMENT : excludePaymentId);
        return count == null ? 0 : count;
    }
}
