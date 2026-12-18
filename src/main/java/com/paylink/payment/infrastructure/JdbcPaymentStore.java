package com.paylink.payment.infrastructure;

import com.paylink.common.Money;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.RefundStatus;
import com.paylink.payment.application.PaymentStore;
import com.paylink.payment.domain.BillInquiry;
import com.paylink.payment.domain.IdempotencyRecord;
import com.paylink.payment.domain.Payment;
import com.paylink.payment.domain.PaymentTransition;
import com.paylink.payment.domain.RefundRequest;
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
 * Payment Processing storage in PostgreSQL (tables payment, payment_transition, bill_inquiry, idempotency_record
 * and refund_request). A transaction that already exists, for example the payment transaction, is joined, so a
 * state change, its ledger rows and its audit record are saved together (ADR 0001).
 */
@Repository
public class JdbcPaymentStore implements PaymentStore {

    private static final String PAYMENT_COLUMNS = "id, reference, account_id, agent_id, biller_service_id,"
            + " inquiry_id, biller_reference, bill_amount, fee_amount, total_amount, status, failure_reason,"
            + " created_at, updated_at";
    private static final String INQUIRY_COLUMNS = "id, inquiry_reference, account_id, biller_service_id,"
            + " input_values, bill_amount, fee_amount, total_amount, created_at, expires_at";
    private static final String REFUND_COLUMNS = "id, payment_id, requested_by, status, reason, decision_reason,"
            + " requested_at, decided_at";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public JdbcPaymentStore(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return tx.execute(status -> work.get());
    }

    @Override
    public Payment insertPayment(Payment payment) {
        jdbc.update("INSERT INTO payment (" + PAYMENT_COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                payment.id(), payment.reference(), payment.accountId(), payment.agentId(), payment.billerServiceId(),
                payment.inquiryId(), payment.billerReference(), payment.billAmount().amount(),
                payment.feeAmount().amount(), payment.totalAmount().amount(), payment.status().name(),
                payment.failureReason(), Timestamp.from(payment.createdAt()), Timestamp.from(payment.updatedAt()));
        return payment;
    }

    @Override
    public Optional<Payment> findPayment(UUID paymentId) {
        return jdbc.query("SELECT " + PAYMENT_COLUMNS + " FROM payment WHERE id = ?",
                (rs, rowNum) -> mapPayment(rs), paymentId).stream().findFirst();
    }

    @Override
    public Optional<Payment> lockPayment(UUID paymentId) {
        return jdbc.query("SELECT " + PAYMENT_COLUMNS + " FROM payment WHERE id = ? FOR UPDATE",
                (rs, rowNum) -> mapPayment(rs), paymentId).stream().findFirst();
    }

    @Override
    public Optional<Payment> findPaymentByReference(String reference) {
        return jdbc.query("SELECT " + PAYMENT_COLUMNS + " FROM payment WHERE reference = ?",
                (rs, rowNum) -> mapPayment(rs), reference).stream().findFirst();
    }

    @Override
    public Optional<Payment> findPaymentByBillerReference(String billerReference) {
        return jdbc.query("SELECT " + PAYMENT_COLUMNS + " FROM payment WHERE biller_reference = ?"
                + " ORDER BY created_at DESC LIMIT 1", (rs, rowNum) -> mapPayment(rs), billerReference)
                .stream().findFirst();
    }

    @Override
    public List<Payment> listPaymentsOfAccount(UUID accountId, int page, int size) {
        return jdbc.query("SELECT " + PAYMENT_COLUMNS + " FROM payment WHERE account_id = ?"
                + " ORDER BY created_at DESC, reference DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> mapPayment(rs), accountId, size, (long) page * size);
    }

    @Override
    public Payment updatePayment(Payment payment) {
        jdbc.update("UPDATE payment SET biller_reference = ?, status = ?, failure_reason = ?, updated_at = ?"
                + " WHERE id = ?", payment.billerReference(), payment.status().name(), payment.failureReason(),
                Timestamp.from(payment.updatedAt()), payment.id());
        return payment;
    }

    @Override
    public PaymentTransition insertTransition(PaymentTransition transition) {
        Long id = jdbc.queryForObject("INSERT INTO payment_transition (payment_id, from_status, to_status, reason,"
                + " created_at) VALUES (?, ?, ?, ?, ?) RETURNING id", Long.class, transition.paymentId(),
                transition.fromStatus() == null ? null : transition.fromStatus().name(),
                transition.toStatus().name(), transition.reason(), Timestamp.from(transition.createdAt()));
        return new PaymentTransition(id, transition.paymentId(), transition.fromStatus(), transition.toStatus(),
                transition.reason(), transition.createdAt());
    }

    @Override
    public List<PaymentTransition> transitionsOf(UUID paymentId) {
        return jdbc.query("SELECT id, payment_id, from_status, to_status, reason, created_at FROM payment_transition"
                + " WHERE payment_id = ? ORDER BY id", (rs, rowNum) -> {
                    String from = rs.getString("from_status");
                    return new PaymentTransition(rs.getLong("id"), rs.getObject("payment_id", UUID.class),
                            from == null ? null : PaymentStatus.valueOf(from),
                            PaymentStatus.valueOf(rs.getString("to_status")), rs.getString("reason"),
                            rs.getTimestamp("created_at").toInstant());
                }, paymentId);
    }

    @Override
    public BillInquiry insertInquiry(BillInquiry inquiry) {
        Long id = jdbc.queryForObject("INSERT INTO bill_inquiry (inquiry_reference, account_id, biller_service_id,"
                + " input_values, bill_amount, fee_amount, total_amount, created_at, expires_at)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id", Long.class, inquiry.inquiryReference(),
                inquiry.accountId(), inquiry.billerServiceId(), inquiry.inputValues(), inquiry.billAmount().amount(),
                inquiry.feeAmount().amount(), inquiry.totalAmount().amount(), Timestamp.from(inquiry.createdAt()),
                Timestamp.from(inquiry.expiresAt()));
        return new BillInquiry(id, inquiry.inquiryReference(), inquiry.accountId(), inquiry.billerServiceId(),
                inquiry.inputValues(), inquiry.billAmount(), inquiry.feeAmount(), inquiry.totalAmount(),
                inquiry.createdAt(), inquiry.expiresAt());
    }

    @Override
    public Optional<BillInquiry> findInquiryByReference(String inquiryReference) {
        return jdbc.query("SELECT " + INQUIRY_COLUMNS + " FROM bill_inquiry WHERE inquiry_reference = ?",
                (rs, rowNum) -> mapInquiry(rs), inquiryReference).stream().findFirst();
    }

    @Override
    public Optional<IdempotencyRecord> findIdempotency(UUID accountId, String idempotencyKey) {
        return jdbc.query("SELECT id, account_id, payment_id, idempotency_key, request_fingerprint"
                + " FROM idempotency_record WHERE account_id = ? AND idempotency_key = ?",
                (rs, rowNum) -> new IdempotencyRecord(rs.getLong("id"), rs.getObject("account_id", UUID.class),
                        rs.getObject("payment_id", UUID.class), rs.getString("idempotency_key"),
                        rs.getString("request_fingerprint")), accountId, idempotencyKey).stream().findFirst();
    }

    @Override
    public boolean insertIdempotencyIfAbsent(IdempotencyRecord record) {
        int rows = jdbc.update("INSERT INTO idempotency_record (account_id, payment_id, idempotency_key,"
                + " request_fingerprint) VALUES (?, ?, ?, ?) ON CONFLICT (account_id, idempotency_key) DO NOTHING",
                record.accountId(), record.paymentId(), record.idempotencyKey(), record.requestFingerprint());
        return rows > 0;
    }

    @Override
    public RefundRequest insertRefundRequest(RefundRequest request) {
        Long id = jdbc.queryForObject("INSERT INTO refund_request (payment_id, requested_by, status, reason,"
                + " requested_at) VALUES (?, ?, ?, ?, ?) RETURNING id", Long.class, request.paymentId(),
                request.requestedBy(), request.status().name(), request.reason(),
                Timestamp.from(request.requestedAt()));
        return new RefundRequest(id, request.paymentId(), request.requestedBy(), request.status(), request.reason(),
                request.decisionReason(), request.requestedAt(), request.decidedAt());
    }

    @Override
    public Optional<RefundRequest> findRefundRequest(long requestId) {
        return jdbc.query("SELECT " + REFUND_COLUMNS + " FROM refund_request WHERE id = ?",
                (rs, rowNum) -> mapRefund(rs), requestId).stream().findFirst();
    }

    @Override
    public Optional<RefundRequest> lockRefundRequest(long requestId) {
        return jdbc.query("SELECT " + REFUND_COLUMNS + " FROM refund_request WHERE id = ? FOR UPDATE",
                (rs, rowNum) -> mapRefund(rs), requestId).stream().findFirst();
    }

    @Override
    public Optional<RefundRequest> findOpenRefundOf(UUID paymentId) {
        return jdbc.query("SELECT " + REFUND_COLUMNS + " FROM refund_request"
                + " WHERE payment_id = ? AND status IN ('PENDING', 'APPROVED')", (rs, rowNum) -> mapRefund(rs),
                paymentId).stream().findFirst();
    }

    @Override
    public RefundRequest updateRefundRequest(RefundRequest request) {
        jdbc.update("UPDATE refund_request SET status = ?, decision_reason = ?, decided_at = ? WHERE id = ?",
                request.status().name(), request.decisionReason(),
                request.decidedAt() == null ? null : Timestamp.from(request.decidedAt()), request.id());
        return request;
    }

    @Override
    public List<RefundRequest> listRefundRequests(RefundStatus status) {
        if (status == null) {
            return jdbc.query("SELECT " + REFUND_COLUMNS + " FROM refund_request ORDER BY id",
                    (rs, rowNum) -> mapRefund(rs));
        }
        return jdbc.query("SELECT " + REFUND_COLUMNS + " FROM refund_request WHERE status = ? ORDER BY id",
                (rs, rowNum) -> mapRefund(rs), status.name());
    }

    private static Payment mapPayment(ResultSet rs) throws SQLException {
        long inquiryId = rs.getLong("inquiry_id");
        boolean noInquiry = rs.wasNull();
        return new Payment(rs.getObject("id", UUID.class), rs.getString("reference"),
                rs.getObject("account_id", UUID.class), rs.getObject("agent_id", UUID.class),
                rs.getLong("biller_service_id"), noInquiry ? null : inquiryId, rs.getString("biller_reference"),
                Money.of(rs.getBigDecimal("bill_amount")), Money.of(rs.getBigDecimal("fee_amount")),
                Money.of(rs.getBigDecimal("total_amount")), PaymentStatus.valueOf(rs.getString("status")),
                rs.getString("failure_reason"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private static BillInquiry mapInquiry(ResultSet rs) throws SQLException {
        Instant createdAt = rs.getTimestamp("created_at").toInstant();
        return new BillInquiry(rs.getLong("id"), rs.getString("inquiry_reference"),
                rs.getObject("account_id", UUID.class), rs.getLong("biller_service_id"), rs.getString("input_values"),
                Money.of(rs.getBigDecimal("bill_amount")), Money.of(rs.getBigDecimal("fee_amount")),
                Money.of(rs.getBigDecimal("total_amount")), createdAt, rs.getTimestamp("expires_at").toInstant());
    }

    private static RefundRequest mapRefund(ResultSet rs) throws SQLException {
        Timestamp decidedAt = rs.getTimestamp("decided_at");
        return new RefundRequest(rs.getLong("id"), rs.getObject("payment_id", UUID.class),
                rs.getObject("requested_by", UUID.class), RefundStatus.valueOf(rs.getString("status")),
                rs.getString("reason"), rs.getString("decision_reason"),
                rs.getTimestamp("requested_at").toInstant(), decidedAt == null ? null : decidedAt.toInstant());
    }
}
