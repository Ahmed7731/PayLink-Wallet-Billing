package com.paylink.reconciliation.infrastructure;

import com.paylink.common.Money;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import com.paylink.reconciliation.api.DifferenceType;
import com.paylink.reconciliation.api.ReviewStatus;
import com.paylink.reconciliation.application.ReconciliationStore;
import com.paylink.reconciliation.domain.ReconciliationDifference;
import com.paylink.reconciliation.domain.SettlementFile;
import com.paylink.reconciliation.domain.SettlementRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** JDBC storage for settlement_file, settlement_record and reconciliation_difference (FR-26). */
public class JdbcReconciliationStore implements ReconciliationStore {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private static final String SETTLEMENT_FILE_SELECT =
            "SELECT id, biller_id, business_date, file_name, received_at, reconciled_at FROM settlement_file";

    private static final String DIFFERENCE_SELECT =
            "SELECT d.id, d.settlement_file_id, d.settlement_record_id, d.payment_id, d.reviewed_by,"
                    + " d.difference_type, d.review_status, d.created_at,"
                    + " sr.biller_reference AS sr_biller_reference, sr.amount AS sr_amount,"
                    + " p.biller_reference AS p_biller_reference, p.bill_amount AS p_bill_amount"
                    + " FROM reconciliation_difference d"
                    + " LEFT JOIN settlement_record sr ON sr.id = d.settlement_record_id"
                    + " LEFT JOIN payment p ON p.id = d.payment_id";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public JdbcReconciliationStore(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return tx.execute(status -> work.get());
    }

    @Override
    public SettlementFile insertFile(SettlementFile file) {
        Long id = jdbc.queryForObject(
                "INSERT INTO settlement_file (biller_id, business_date, file_name, received_at)"
                        + " VALUES (?, ?, ?, ?) RETURNING id",
                Long.class, file.billerId(), java.sql.Date.valueOf(file.businessDate()), file.fileName(),
                Timestamp.from(file.receivedAt()));
        return new SettlementFile(id, file.billerId(), file.businessDate(), file.fileName(),
                file.receivedAt(), null);
    }

    @Override
    public void insertRecords(List<SettlementRecord> records) {
        for (SettlementRecord r : records) {
            jdbc.update(
                    "INSERT INTO settlement_record (settlement_file_id, biller_reference, amount, status)"
                            + " VALUES (?, ?, ?, ?)",
                    r.settlementFileId(), r.billerReference(), r.amount().amount(), r.status());
        }
    }

    @Override
    public Optional<SettlementFile> findFile(long settlementFileId) {
        return jdbc.query(SETTLEMENT_FILE_SELECT + " WHERE id = ?",
                (rs, n) -> mapSettlementFile(rs), settlementFileId).stream().findFirst();
    }

    @Override
    public Optional<SettlementFile> findFileByBillerDateName(long billerId, LocalDate businessDate,
                                                             String fileName) {
        return jdbc.query(SETTLEMENT_FILE_SELECT
                        + " WHERE biller_id = ? AND business_date = ? AND file_name = ? ORDER BY id LIMIT 1",
                (rs, n) -> mapSettlementFile(rs),
                billerId, java.sql.Date.valueOf(businessDate), fileName).stream().findFirst();
    }

    @Override
    public SettlementFile markReconciled(long settlementFileId, Instant at) {
        jdbc.update("UPDATE settlement_file SET reconciled_at = ? WHERE id = ?",
                Timestamp.from(at), settlementFileId);
        return findFile(settlementFileId).orElseThrow(
                () -> new IllegalStateException("Settlement file disappeared: " + settlementFileId));
    }

    @Override
    public List<SettlementRecord> recordsOf(long settlementFileId) {
        return jdbc.query(
                "SELECT id, settlement_file_id, biller_reference, amount, status"
                        + " FROM settlement_record WHERE settlement_file_id = ? ORDER BY id",
                (rs, n) -> new SettlementRecord(
                        rs.getLong("id"),
                        rs.getLong("settlement_file_id"),
                        rs.getString("biller_reference"),
                        Money.of(rs.getBigDecimal("amount")),
                        rs.getString("status")),
                settlementFileId);
    }

    @Override
    public List<ReconciliationDifference> differencesOfFile(long settlementFileId) {
        return jdbc.query(DIFFERENCE_SELECT + " WHERE d.settlement_file_id = ? ORDER BY d.id",
                (rs, n) -> mapDifference(rs), settlementFileId);
    }

    @Override
    public List<ReconciliationDifference> findDifferences(ReviewStatus status) {
        if (status == null) {
            return jdbc.query(DIFFERENCE_SELECT + " ORDER BY d.id", (rs, n) -> mapDifference(rs));
        }
        return jdbc.query(DIFFERENCE_SELECT + " WHERE d.review_status = ? ORDER BY d.id",
                (rs, n) -> mapDifference(rs), status.name());
    }

    @Override
    public Optional<ReconciliationDifference> findDifference(long differenceId) {
        return jdbc.query(DIFFERENCE_SELECT + " WHERE d.id = ?", (rs, n) -> mapDifference(rs), differenceId)
                .stream().findFirst();
    }

    @Override
    public ReconciliationDifference insertDifference(ReconciliationDifference d) {
        Long id = jdbc.queryForObject(
                "INSERT INTO reconciliation_difference"
                        + " (settlement_file_id, settlement_record_id, payment_id, difference_type,"
                        + "  review_status, created_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class,
                d.settlementFileId(), d.settlementRecordId(), d.paymentId(),
                d.differenceType().name(), d.reviewStatus().name(),
                Timestamp.from(d.createdAt()));
        return new ReconciliationDifference(id, d.settlementFileId(), d.settlementRecordId(), d.paymentId(),
                d.billerReference(), d.paylinkAmount(), d.billerAmount(), d.differenceType(),
                d.reviewStatus(), d.reviewedBy(), d.createdAt());
    }

    @Override
    public ReconciliationDifference updateDifferenceReview(long differenceId, ReviewStatus status,
                                                           Long staffUserId, Instant decidedAt) {
        jdbc.update("UPDATE reconciliation_difference SET review_status = ?, reviewed_by = ? WHERE id = ?",
                status.name(), staffUserId, differenceId);
        return findDifference(differenceId).orElseThrow(
                () -> new IllegalStateException("Difference disappeared: " + differenceId));
    }

    @Override
    public List<PaymentView> findPaymentsForBillerOnDate(long billerId, LocalDate businessDate) {
        Instant start = businessDate.atStartOfDay(CAIRO).toInstant();
        Instant end = businessDate.plusDays(1).atStartOfDay(CAIRO).toInstant();
        return jdbc.query(
                "SELECT p.id, p.reference, p.account_id, p.agent_id, p.biller_service_id, p.inquiry_id,"
                        + " p.biller_reference, p.bill_amount, p.fee_amount, p.total_amount, p.status,"
                        + " p.failure_reason, p.created_at, p.updated_at"
                        + " FROM payment p"
                        + " JOIN biller_service bs ON bs.id = p.biller_service_id"
                        + " WHERE bs.biller_id = ? AND p.created_at >= ? AND p.created_at < ?"
                        + " AND p.status IN ('COMPLETED','FAILED','REFUNDED','UNKNOWN','SENT_TO_BILLER')"
                        + " ORDER BY p.created_at",
                (rs, n) -> new PaymentView(
                        rs.getObject("id", UUID.class),
                        rs.getString("reference"),
                        rs.getObject("account_id", UUID.class),
                        rs.getObject("agent_id", UUID.class),
                        rs.getLong("biller_service_id"),
                        rs.getObject("inquiry_id", Long.class),
                        rs.getString("biller_reference"),
                        Money.of(rs.getBigDecimal("bill_amount")),
                        Money.of(rs.getBigDecimal("fee_amount")),
                        Money.of(rs.getBigDecimal("total_amount")),
                        PaymentStatus.valueOf(rs.getString("status")),
                        rs.getString("failure_reason"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant()),
                billerId, Timestamp.from(start), Timestamp.from(end));
    }

    private static SettlementFile mapSettlementFile(ResultSet rs) throws SQLException {
        Timestamp reconciled = rs.getTimestamp("reconciled_at");
        return new SettlementFile(
                rs.getLong("id"),
                rs.getLong("biller_id"),
                rs.getObject("business_date", LocalDate.class),
                rs.getString("file_name"),
                rs.getTimestamp("received_at").toInstant(),
                reconciled == null ? null : reconciled.toInstant());
    }

    private static ReconciliationDifference mapDifference(ResultSet rs) throws SQLException {
        String billerReference = rs.getString("sr_biller_reference");
        if (billerReference == null) {
            billerReference = rs.getString("p_biller_reference");
        }
        java.math.BigDecimal srAmount = rs.getBigDecimal("sr_amount");
        java.math.BigDecimal pAmount = rs.getBigDecimal("p_bill_amount");
        return new ReconciliationDifference(
                rs.getLong("id"),
                rs.getLong("settlement_file_id"),
                rs.getObject("settlement_record_id", Long.class),
                rs.getObject("payment_id", UUID.class),
                billerReference,
                pAmount == null ? null : Money.of(pAmount),
                srAmount == null ? null : Money.of(srAmount),
                DifferenceType.valueOf(rs.getString("difference_type")),
                ReviewStatus.valueOf(rs.getString("review_status")),
                rs.getObject("reviewed_by", Long.class),
                rs.getTimestamp("created_at").toInstant());
    }
}