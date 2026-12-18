package com.paylink.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.common.Money;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import com.paylink.reconciliation.api.DifferenceType;
import com.paylink.reconciliation.api.ReviewStatus;
import com.paylink.reconciliation.domain.ReconciliationDifference;
import com.paylink.reconciliation.domain.SettlementFile;
import com.paylink.reconciliation.domain.SettlementRecord;
import com.paylink.reconciliation.infrastructure.JdbcReconciliationStore;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

class JdbcReconciliationStoreTest {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private JdbcTemplate jdbc;
    private PlatformTransactionManager transactionManager;
    private JdbcReconciliationStore store;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        store = new JdbcReconciliationStore(jdbc, transactionManager);
    }

    // ---------- helpers ----------

    @SuppressWarnings("unchecked")
    private void stubQuery(ResultSet rs, boolean hasRow) {
        org.mockito.stubbing.Answer<List<Object>> answer = invocation -> {
            if (!hasRow) {
                return List.of();
            }
            RowMapper<Object> mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(rs, 0));
        };
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(answer);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenAnswer(answer);
    }

    private ResultSet settlementFileRow(long id, LocalDate date, Instant received, Instant reconciled)
            throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id")).thenReturn(id);
        when(rs.getLong("biller_id")).thenReturn(1L);
        when(rs.getObject("business_date", LocalDate.class)).thenReturn(date);
        when(rs.getString("file_name")).thenReturn("file.csv");
        when(rs.getTimestamp("received_at")).thenReturn(Timestamp.from(received));
        when(rs.getTimestamp("reconciled_at"))
                .thenReturn(reconciled == null ? null : Timestamp.from(reconciled));
        return rs;
    }

    private ResultSet differenceRow(long id,
                                    Long settlementRecordId,
                                    UUID paymentId,
                                    String srReference,
                                    String pReference,
                                    BigDecimal srAmount,
                                    BigDecimal pAmount,
                                    DifferenceType type,
                                    ReviewStatus status,
                                    Long reviewedBy,
                                    Instant createdAt) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id")).thenReturn(id);
        when(rs.getLong("settlement_file_id")).thenReturn(10L);
        when(rs.getObject("settlement_record_id", Long.class)).thenReturn(settlementRecordId);
        when(rs.getObject("payment_id", UUID.class)).thenReturn(paymentId);
        when(rs.getObject("reviewed_by", Long.class)).thenReturn(reviewedBy);
        when(rs.getString("difference_type")).thenReturn(type.name());
        when(rs.getString("review_status")).thenReturn(status.name());
        when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(createdAt));
        when(rs.getString("sr_biller_reference")).thenReturn(srReference);
        when(rs.getString("p_biller_reference")).thenReturn(pReference);
        when(rs.getBigDecimal("sr_amount")).thenReturn(srAmount);
        when(rs.getBigDecimal("p_bill_amount")).thenReturn(pAmount);
        return rs;
    }

    // ---------- tests ----------

    @Test
    void inTransactionRunsWorkAndCommits() {
        String result = store.inTransaction(() -> "ok");

        assertEquals("ok", result);
        verify(transactionManager).getTransaction(any());
        verify(transactionManager).commit(any());
    }

    @Test
    void insertFileUsesReturningIdAndKeepsInputFields() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(42L);

        LocalDate date = LocalDate.of(2026, 12, 15);
        Instant received = Instant.parse("2026-12-15T10:00:00Z");

        SettlementFile result = store.insertFile(
                new SettlementFile(0, 1L, date, "file.csv", received, null));

        assertEquals(42L, result.id());
        assertEquals(1L, result.billerId());
        assertEquals(date, result.businessDate());
        assertEquals("file.csv", result.fileName());
        assertEquals(received, result.receivedAt());
        assertNull(result.reconciledAt());

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(anyString(), eq(Long.class), argsCaptor.capture());
        Object[] args = argsCaptor.getValue();
        assertEquals(4, args.length);
        assertEquals(1L, args[0]);
        assertEquals(java.sql.Date.valueOf(date), args[1]);
        assertEquals("file.csv", args[2]);
        assertEquals(Timestamp.from(received), args[3]);
    }

    @Test
    void insertRecordsInsertsEachRecord() {
        store.insertRecords(List.of(
                new SettlementRecord(1, 10, "EC-1", Money.of("350.00"), "PAID"),
                new SettlementRecord(2, 10, "EC-2", Money.of("120.50"), "PAID")));

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, times(2)).update(anyString(), argsCaptor.capture());

        List<Object[]> all = argsCaptor.getAllValues();
        assertEquals(4, all.get(0).length);
        assertEquals(10L, all.get(0)[0]);
        assertEquals("EC-1", all.get(0)[1]);
        assertEquals(new BigDecimal("350.00"), all.get(0)[2]);
        assertEquals("PAID", all.get(0)[3]);

        assertEquals(10L, all.get(1)[0]);
        assertEquals("EC-2", all.get(1)[1]);
        assertEquals(new BigDecimal("120.50"), all.get(1)[2]);
        assertEquals("PAID", all.get(1)[3]);
    }

    @Test
    void findFileMapsSettlementFileRow() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 15);
        Instant received = Instant.parse("2026-12-15T10:00:00Z");
        stubQuery(settlementFileRow(7L, date, received, null), true);

        Optional<SettlementFile> result = store.findFile(7L);

        assertTrue(result.isPresent());
        assertEquals(7L, result.get().id());
        assertEquals(1L, result.get().billerId());
        assertEquals(date, result.get().businessDate());
        assertEquals("file.csv", result.get().fileName());
        assertEquals(received, result.get().receivedAt());
        assertNull(result.get().reconciledAt());

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(anyString(), any(RowMapper.class), argsCaptor.capture());
        assertEquals(1, argsCaptor.getValue().length);
        assertEquals(7L, argsCaptor.getValue()[0]);
    }

    @Test
    void findFileReturnsEmptyWhenNoRow() {
        stubQuery(null, false);

        assertTrue(store.findFile(999L).isEmpty());
    }

    @Test
    void findFileByBillerDateNamePassesBillerDateAndFileName() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 15);
        Instant received = Instant.parse("2026-12-15T10:00:00Z");
        stubQuery(settlementFileRow(8L, date, received, null), true);

        Optional<SettlementFile> result = store.findFileByBillerDateName(1L, date, "file.csv");

        assertTrue(result.isPresent());
        assertEquals(8L, result.get().id());

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(anyString(), any(RowMapper.class), argsCaptor.capture());
        Object[] args = argsCaptor.getValue();
        assertEquals(3, args.length);
        assertEquals(1L, args[0]);
        assertEquals(java.sql.Date.valueOf(date), args[1]);
        assertEquals("file.csv", args[2]);
    }

    @Test
    void markReconciledUpdatesTimestampAndReturnsFileWithReconciledAt() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 15);
        Instant received = Instant.parse("2026-12-15T10:00:00Z");
        Instant reconciled = Instant.parse("2026-12-15T11:00:00Z");
        stubQuery(settlementFileRow(9L, date, received, reconciled), true);

        SettlementFile result = store.markReconciled(9L, reconciled);

        assertEquals(reconciled, result.reconciledAt());
        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(anyString(), argsCaptor.capture());
        Object[] args = argsCaptor.getValue();
        assertEquals(2, args.length);
        assertEquals(Timestamp.from(reconciled), args[0]);
        assertEquals(9L, args[1]);
    }

    @Test
    void recordsOfMapsRows() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id")).thenReturn(5L);
        when(rs.getLong("settlement_file_id")).thenReturn(10L);
        when(rs.getString("biller_reference")).thenReturn("EC-1");
        when(rs.getBigDecimal("amount")).thenReturn(new BigDecimal("350.00"));
        when(rs.getString("status")).thenReturn("PAID");
        stubQuery(rs, true);

        List<SettlementRecord> records = store.recordsOf(10L);

        assertEquals(1, records.size());
        assertEquals(5L, records.get(0).id());
        assertEquals(10L, records.get(0).settlementFileId());
        assertEquals("EC-1", records.get(0).billerReference());
        assertEquals(Money.of("350.00"), records.get(0).amount());
        assertEquals("PAID", records.get(0).status());

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(anyString(), any(RowMapper.class), argsCaptor.capture());
        assertEquals(10L, argsCaptor.getValue()[0]);
    }

    @Test
    void differencesOfFileMapsRows() throws Exception {
        UUID paymentId = UUID.randomUUID();
        Instant created = Instant.parse("2026-12-15T10:00:00Z");
        stubQuery(differenceRow(
                3L, 7L, paymentId, "EC-1", "EC-1",
                new BigDecimal("350.00"), new BigDecimal("350.00"),
                DifferenceType.MISSING_IN_SETTLEMENT, ReviewStatus.OPEN, null, created), true);

        List<ReconciliationDifference> differences = store.differencesOfFile(10L);

        assertEquals(1, differences.size());
        assertEquals(3L, differences.get(0).id());
        assertEquals(paymentId, differences.get(0).paymentId());
        assertEquals(DifferenceType.MISSING_IN_SETTLEMENT, differences.get(0).differenceType());
        assertEquals(ReviewStatus.OPEN, differences.get(0).reviewStatus());

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(anyString(), any(RowMapper.class), argsCaptor.capture());
        assertEquals(10L, argsCaptor.getValue()[0]);
    }

    @Test
    void findDifferencesHandlesNullAndStatusFilter() throws Exception {
        UUID paymentId = UUID.randomUUID();
        Instant created = Instant.parse("2026-12-15T10:00:00Z");
        stubQuery(differenceRow(
                4L, null, paymentId, "P-REF", "P-REF",
                new BigDecimal("350.00"), new BigDecimal("350.00"),
                DifferenceType.AMOUNT_MISMATCH, ReviewStatus.OPEN, null, created), true);

        List<ReconciliationDifference> all = store.findDifferences(null);
        List<ReconciliationDifference> open = store.findDifferences(ReviewStatus.OPEN);

        assertEquals(1, all.size());
        assertEquals(1, open.size());

        verify(jdbc).query(anyString(), any(RowMapper.class));
        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(anyString(), any(RowMapper.class), argsCaptor.capture());
        assertEquals(1, argsCaptor.getValue().length);
        assertEquals("OPEN", argsCaptor.getValue()[0]);
    }

    @Test
    void findDifferenceMapsFallbackReferenceAndAmounts() throws Exception {
        UUID paymentId = UUID.randomUUID();
        Instant created = Instant.parse("2026-12-15T10:00:00Z");
        stubQuery(differenceRow(
                5L, null, paymentId,
                null, "PAY-REF", // sr reference null -> fallback to payment reference
                null, new BigDecimal("350.00"), // sr amount null -> billerAmount null
                DifferenceType.AMOUNT_MISMATCH, ReviewStatus.OPEN, null, created), true);

        Optional<ReconciliationDifference> result = store.findDifference(5L);

        assertTrue(result.isPresent());
        assertEquals("PAY-REF", result.get().billerReference());
        assertEquals(Money.of("350.00"), result.get().paylinkAmount());
        assertNull(result.get().billerAmount());
        assertEquals(DifferenceType.AMOUNT_MISMATCH, result.get().differenceType());
    }

    @Test
    void insertDifferenceUsesReturningIdAndReturnsDifference() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(99L);

        ReconciliationDifference input = new ReconciliationDifference(
                0, 10L, 7L, UUID.randomUUID(), "EC-1",
                Money.of("350.00"), Money.of("350.00"),
                DifferenceType.AMOUNT_MISMATCH, ReviewStatus.OPEN, null,
                Instant.parse("2026-12-15T10:00:00Z"));

        ReconciliationDifference result = store.insertDifference(input);

        assertEquals(99L, result.id());
        assertEquals(10L, result.settlementFileId());
        assertEquals(7L, result.settlementRecordId());
        assertEquals(input.paymentId(), result.paymentId());
        assertEquals("EC-1", result.billerReference());
        assertEquals(DifferenceType.AMOUNT_MISMATCH, result.differenceType());
        assertEquals(ReviewStatus.OPEN, result.reviewStatus());

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(anyString(), eq(Long.class), argsCaptor.capture());
        Object[] args = argsCaptor.getValue();
        assertEquals(6, args.length);
        assertEquals(10L, args[0]);
        assertEquals(7L, args[1]);
        assertEquals(input.paymentId(), args[2]);
        assertEquals("AMOUNT_MISMATCH", args[3]);
        assertEquals("OPEN", args[4]);
        assertEquals(Timestamp.from(input.createdAt()), args[5]);
    }

    @Test
    void updateDifferenceReviewUpdatesAndReturnsUpdatedDifference() throws Exception {
        Instant created = Instant.parse("2026-12-15T10:00:00Z");
        UUID paymentId = UUID.randomUUID();
        stubQuery(differenceRow(
                6L, null, paymentId, "EC-1", "EC-1",
                new BigDecimal("350.00"), new BigDecimal("350.00"),
                DifferenceType.AMOUNT_MISMATCH, ReviewStatus.REVIEWED, 7L, created), true);

        ReconciliationDifference result =
                store.updateDifferenceReview(6L, ReviewStatus.REVIEWED, 7L, Instant.parse("2026-12-15T12:00:00Z"));

        assertEquals(ReviewStatus.REVIEWED, result.reviewStatus());
        assertEquals(7L, result.reviewedBy());

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(anyString(), argsCaptor.capture());
        Object[] args = argsCaptor.getValue();
        assertEquals(3, args.length);
        assertEquals("REVIEWED", args[0]);
        assertEquals(7L, args[1]);
        assertEquals(6L, args[2]);
    }

    @Test
    void findPaymentsForBillerOnDateUsesCairoDayWindowAndMapsPayment() throws Exception {
        UUID paymentId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Instant created = Instant.parse("2026-12-15T09:00:00Z");
        Instant updated = Instant.parse("2026-12-15T09:01:00Z");

        ResultSet rs = mock(ResultSet.class);
        when(rs.getObject("id", UUID.class)).thenReturn(paymentId);
        when(rs.getString("reference")).thenReturn("PL-1");
        when(rs.getObject("account_id", UUID.class)).thenReturn(accountId);
        when(rs.getObject("agent_id", UUID.class)).thenReturn(null);
        when(rs.getLong("biller_service_id")).thenReturn(5L);
        when(rs.getObject("inquiry_id", Long.class)).thenReturn(6L);
        when(rs.getString("biller_reference")).thenReturn("EC-1");
        when(rs.getBigDecimal("bill_amount")).thenReturn(new BigDecimal("350.00"));
        when(rs.getBigDecimal("fee_amount")).thenReturn(new BigDecimal("2.50"));
        when(rs.getBigDecimal("total_amount")).thenReturn(new BigDecimal("352.50"));
        when(rs.getString("status")).thenReturn("COMPLETED");
        when(rs.getString("failure_reason")).thenReturn(null);
        when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(created));
        when(rs.getTimestamp("updated_at")).thenReturn(Timestamp.from(updated));
        stubQuery(rs, true);

        LocalDate businessDate = LocalDate.of(2026, 12, 15);
        List<PaymentView> payments = store.findPaymentsForBillerOnDate(1L, businessDate);

        assertEquals(1, payments.size());
        PaymentView p = payments.get(0);
        assertEquals(paymentId, p.id());
        assertEquals("PL-1", p.reference());
        assertEquals(accountId, p.accountId());
        assertNull(p.agentId());
        assertEquals(5L, p.billerServiceId());
        assertEquals(6L, p.inquiryId());
        assertEquals("EC-1", p.billerReference());
        assertEquals(Money.of("350.00"), p.billAmount());
        assertEquals(Money.of("2.50"), p.feeAmount());
        assertEquals(Money.of("352.50"), p.totalAmount());
        assertEquals(PaymentStatus.COMPLETED, p.status());
        assertNull(p.failureReason());
        assertEquals(created, p.createdAt());
        assertEquals(updated, p.updatedAt());

        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(anyString(), any(RowMapper.class), argsCaptor.capture());
        Object[] args = argsCaptor.getValue();
        assertEquals(3, args.length);
        assertEquals(1L, args[0]);
        assertEquals(Timestamp.from(businessDate.atStartOfDay(CAIRO).toInstant()), args[1]);
        assertEquals(Timestamp.from(businessDate.plusDays(1).atStartOfDay(CAIRO).toInstant()), args[2]);
    }
}