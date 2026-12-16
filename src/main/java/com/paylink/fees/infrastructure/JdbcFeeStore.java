package com.paylink.fees.infrastructure;

import com.paylink.common.Money;
import com.paylink.fees.application.FeeStore;
import com.paylink.fees.domain.Commission;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeStrategyType;
import com.paylink.fees.domain.Promotion;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Fees and commissions storage in PostgreSQL (tables fee_rule, promotion and commission).
 */
@Repository
public class JdbcFeeStore implements FeeStore {

    private static final String RULE_COLUMNS = "id, biller_service_id, strategy_type, fixed_fee, percent_rate,"
            + " min_fee, tier_threshold, low_fee, high_fee";

    private final JdbcTemplate jdbc;

    public JdbcFeeStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<FeeRule> findRuleForService(long billerServiceId) {
        return jdbc.query("SELECT " + RULE_COLUMNS + " FROM fee_rule WHERE biller_service_id = ?",
                (rs, rowNum) -> mapRule(rs), billerServiceId).stream().findFirst();
    }

    @Override
    public Optional<Promotion> findPromotionFor(long billerId, LocalDate day) {
        return jdbc.query("SELECT id, biller_id, start_date, end_date, active FROM promotion"
                + " WHERE biller_id = ? AND active AND start_date <= ? AND end_date >= ?"
                + " ORDER BY start_date DESC LIMIT 1",
                (rs, rowNum) -> new Promotion(rs.getLong("id"), rs.getLong("biller_id"),
                        rs.getDate("start_date").toLocalDate(), rs.getDate("end_date").toLocalDate(),
                        rs.getBoolean("active")),
                billerId, Date.valueOf(day), Date.valueOf(day)).stream().findFirst();
    }

    @Override
    public Optional<Commission> findCommission(UUID paymentId) {
        return jdbc.query("SELECT id, payment_id, agent_id, amount, created_at FROM commission WHERE payment_id = ?",
                (rs, rowNum) -> mapCommission(rs), paymentId).stream().findFirst();
    }

    @Override
    public boolean insertCommissionIfAbsent(Commission commission) {
        int rows = jdbc.update("INSERT INTO commission (payment_id, agent_id, amount, created_at)"
                + " VALUES (?, ?, ?, ?) ON CONFLICT (payment_id) DO NOTHING",
                commission.paymentId(), commission.agentId(), commission.amount().amount(),
                Timestamp.from(commission.createdAt()));
        return rows > 0;
    }

    private static FeeRule mapRule(ResultSet rs) throws SQLException {
        BigDecimal rate = rs.getBigDecimal("percent_rate");
        return new FeeRule(rs.getLong("id"), rs.getLong("biller_service_id"),
                FeeStrategyType.valueOf(rs.getString("strategy_type")), money(rs, "fixed_fee"), rate,
                money(rs, "min_fee"), money(rs, "tier_threshold"), money(rs, "low_fee"), money(rs, "high_fee"));
    }

    private static Money money(ResultSet rs, String column) throws SQLException {
        BigDecimal value = rs.getBigDecimal(column);
        return value == null ? null : Money.of(value);
    }

    private static Commission mapCommission(ResultSet rs) throws SQLException {
        return new Commission(rs.getLong("id"), rs.getObject("payment_id", UUID.class),
                rs.getObject("agent_id", UUID.class), Money.of(rs.getBigDecimal("amount")),
                rs.getTimestamp("created_at").toInstant());
    }
}
