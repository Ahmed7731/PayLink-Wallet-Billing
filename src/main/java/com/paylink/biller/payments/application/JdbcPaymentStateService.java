package com.paylink.biller.payments.application;

import com.paylink.accounts.api.WalletService;
import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.payments.api.PaymentStateService;
import com.paylink.biller.payments.api.PaymentStatus;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.paylink.common.audit.AuditRecorder;
import com.paylink.common.events.PaymentCompleted;
import com.paylink.common.events.PaymentFailed;
import com.paylink.common.events.PaymentRefunded;
import com.paylink.common.events.PaymentUnknown;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JdbcPaymentStateService implements PaymentStateService {

    private final JdbcTemplate jdbc;
    private final WalletService walletService;
    private final AuditRecorder audit;
    private final ApplicationEventPublisher events;

    public JdbcPaymentStateService(
            JdbcTemplate jdbc,
            WalletService walletService,
            AuditRecorder audit,
            ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.walletService = walletService;
        this.audit = audit;
        this.events = events;
    }

    @Override
    public PaymentStatus getStatus(UUID paymentId) {
        List<String> rows = jdbc.queryForList(
                "SELECT status FROM payment WHERE id = ?", String.class, paymentId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("PAYMENT_NOT_FOUND", "Payment " + paymentId + " does not exist");
        }
        return PaymentStatus.valueOf(rows.get(0));
    }

    @Override
    public boolean isUnknown(UUID paymentId) {
        return getStatus(paymentId) == PaymentStatus.UNKNOWN;
    }

    @Override
    @Transactional
    public void markSentToBiller(UUID paymentId, String billerReference) {
        PaymentStatus current = getStatus(paymentId);
        if (current == PaymentStatus.SENT_TO_BILLER) {
            return;
        }
        if (current != PaymentStatus.FUNDS_HELD && current != PaymentStatus.INITIATED) {
            throw ApiException.conflict("INVALID_TRANSITION",
                    "Cannot move payment " + paymentId + " from " + current + " to SENT_TO_BILLER");
        }
        updateStatus(paymentId, billerReference, current, PaymentStatus.SENT_TO_BILLER, "Sent to biller");
    }

    @Override
    @Transactional
    public void markUnknown(UUID paymentId, String billerReference, String reason) {
        PaymentStatus current = getStatus(paymentId);
        if (current == PaymentStatus.UNKNOWN || current.isFinal()) {
            return;
        }
        if (current != PaymentStatus.SENT_TO_BILLER) {
            return;
        }
        updateStatus(paymentId, billerReference, current, PaymentStatus.UNKNOWN,
                reason == null ? "Biller timeout" : reason);
        events.publishEvent(new PaymentUnknown(
                paymentId, referenceOf(paymentId), accountOf(paymentId), Instant.now()));
    }

    @Override
    @Transactional
    public boolean applyBillerOutcome(
            UUID paymentId, BillerOutcome outcome, String billerReference, String reason) {

        PaymentStatus current = getStatus(paymentId);
        if (current.isFinal()) {
            return false;
        }
        if (current != PaymentStatus.SENT_TO_BILLER && current != PaymentStatus.UNKNOWN) {
            return false;
        }

        if (outcome == BillerOutcome.CONFIRMED) {
            String ref = billerReference != null ? billerReference : referenceOf(paymentId);
            updateStatus(paymentId, ref, current, PaymentStatus.COMPLETED, "Biller confirmed");
            walletService.capture(paymentId, "payment-service");
            events.publishEvent(new PaymentCompleted(
                    paymentId, referenceOf(paymentId), accountOf(paymentId),
                    totalOf(paymentId), billerOf(paymentId), Instant.now()));
            return true;
        }

        if (outcome == BillerOutcome.REFUSED) {
            String ref = billerReference != null ? billerReference : referenceOf(paymentId);
            String failureReason = reason == null ? "Biller refused" : reason;

            updateStatus(paymentId, ref, current, PaymentStatus.FAILED, failureReason);
            events.publishEvent(new PaymentFailed(
                    paymentId, referenceOf(paymentId), accountOf(paymentId),
                    failureReason, Instant.now()));

            updateStatus(paymentId, ref, PaymentStatus.FAILED, PaymentStatus.REFUNDED, "Hold released");
            walletService.release(paymentId, "payment-service", failureReason);
            events.publishEvent(new PaymentRefunded(
                    paymentId, referenceOf(paymentId), accountOf(paymentId),
                    totalOf(paymentId), Instant.now()));
            return true;
        }

        return false;
    }

    private void updateStatus(UUID paymentId, String billerReference, PaymentStatus from,
                              PaymentStatus to, String reason) {
        jdbc.update(
                "UPDATE payment SET status = ?, biller_reference = COALESCE(?, biller_reference), "
                        + "updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                to.name(), billerReference, paymentId);
        jdbc.update(
                "INSERT INTO payment_transition (payment_id, from_status, to_status, reason) "
                        + "VALUES (?, ?, ?, ?)",
                paymentId, from.name(), to.name(), reason);
        audit.record("SYSTEM", "payment-service", "PAYMENT_" + to.name(),
                "payment", paymentId.toString(), reason);
    }

    private String referenceOf(UUID paymentId) {
        return jdbc.queryForObject("SELECT reference FROM payment WHERE id = ?", String.class, paymentId);
    }

    private UUID accountOf(UUID paymentId) {
        return jdbc.queryForObject("SELECT account_id FROM payment WHERE id = ?", UUID.class, paymentId);
    }

    private Money totalOf(UUID paymentId) {
        BigDecimal total = jdbc.queryForObject("SELECT total_amount FROM payment WHERE id = ?",
                BigDecimal.class, paymentId);
        return Money.of(total);
    }

    private String billerOf(UUID paymentId) {
        return jdbc.queryForObject(
                "SELECT b.code FROM payment p "
                        + "JOIN biller_service bs ON bs.id = p.biller_service_id "
                        + "JOIN biller b ON b.id = bs.biller_id WHERE p.id = ?",
                String.class, paymentId);
    }
}