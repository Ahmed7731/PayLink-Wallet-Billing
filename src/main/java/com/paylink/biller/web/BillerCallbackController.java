package com.paylink.biller.web;

import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.CallbackPayload;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.common.ApiException;
import com.paylink.common.audit.AuditRecorder;
import com.paylink.payment.api.BillerCallbackCommand;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentView;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives TopUpNet callbacks (FR-14).
 * Verifies X-Mock-Secret (A5), deduplicates by eventId in biller_callback_event (V6),
 * delegates payment state changes to PaymentService.applyCallback, and logs ignored duplicates
 * to audit_log and the application log.
 */
@RestController
@RequestMapping("/api/billers/topupnet")
public class BillerCallbackController {

    private static final Logger log = LoggerFactory.getLogger(BillerCallbackController.class);

    private final TopUpNetAdapter topUpNetAdapter;
    private final PaymentService paymentService;
    private final JdbcTemplate jdbc;
    private final AuditRecorder audit;

    public BillerCallbackController(
            TopUpNetAdapter topUpNetAdapter,
            PaymentService paymentService,
            JdbcTemplate jdbc,
            AuditRecorder audit) {
        this.topUpNetAdapter = topUpNetAdapter;
        this.paymentService = paymentService;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @PostMapping("/callback")
    public Map<String, Object> callback(
            @RequestHeader(value = "X-Mock-Secret", required = false) String secret,
            @RequestBody Map<String, Object> body) {

        if (body == null) {
            log.warn("Ignoring invalid TopUpNet callback: empty body");
            return Map.of("ok", false, "status", "IGNORED_INVALID");
        }

        String eventId = body.get("eventId") == null ? null : String.valueOf(body.get("eventId"));
        String billerRef = body.get("topupReference") != null
                ? String.valueOf(body.get("topupReference"))
                : (body.get("billerReference") == null ? "" : String.valueOf(body.get("billerReference")));
        String paymentRef = body.get("paymentReference") == null
                ? "" : String.valueOf(body.get("paymentReference"));
        String outcomeRaw = body.get("status") == null ? "" : String.valueOf(body.get("status"));
        String reason = body.get("reason") == null ? null : String.valueOf(body.get("reason"));

        if (eventId == null || eventId.isBlank() || billerRef == null || billerRef.isBlank()) {
            log.warn("Ignoring invalid TopUpNet callback: eventId='{}' billerRef='{}'", eventId, billerRef);
            return Map.of("ok", false, "status", "IGNORED_INVALID");
        }

        CallbackPayload payload = new CallbackPayload(eventId, billerRef, paymentRef, outcomeRaw, reason, secret);
        PaymentResult verified = topUpNetAdapter.handleCallback(payload);

        if (verified.outcome() == BillerOutcome.UNKNOWN) {
            log.warn("Ignoring invalid TopUpNet callback outcome eventId={} status={}", eventId, outcomeRaw);
            return Map.of("ok", false, "status", "IGNORED_INVALID");
        }

        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM biller_callback_event WHERE event_id = ?",
                Integer.class, eventId);
        if (count != null && count > 0) {
            logIgnoredDuplicate(eventId, billerRef, "Duplicate eventId already in biller_callback_event");
            return Map.of("ok", true, "status", "IGNORED_DUPLICATE");
        }

        String outcome = verified.outcome() == BillerOutcome.CONFIRMED ? "CONFIRMED" : "REFUSED";

        List<String> statuses = jdbc.queryForList(
                "SELECT status FROM payment WHERE biller_reference = ? ORDER BY created_at DESC LIMIT 1",
                String.class, billerRef);
        boolean wasOpen = !statuses.isEmpty()
                && ("SENT_TO_BILLER".equals(statuses.get(0)) || "UNKNOWN".equals(statuses.get(0)));

        PaymentView view;
        try {
            view = paymentService.applyCallback(
                    new BillerCallbackCommand(billerRef, eventId, outcome, reason));
        } catch (ApiException e) {
            if ("CALLBACK_NOT_MATCHED".equals(e.code())) {
                insertEvent(null, eventId, billerRef, outcome, "RECEIVED");
                audit.record("BILLER", "topupnet-callback", "CALLBACK_UNMATCHED",
                        "biller_callback_event", eventId,
                        "Unmatched callback for biller reference " + billerRef);
            }
            throw e;
        }

        String eventStatus = wasOpen ? "APPLIED" : "IGNORED_DUPLICATE";
        if (!wasOpen) {
            log.warn("Ignoring callback for final payment eventId={} billerReference={} status={}",
                    eventId, billerRef, view.status());
        }
        try {
            insertEvent(view.id(), eventId, billerRef, outcome, eventStatus);
        } catch (DuplicateKeyException e) {
            logIgnoredDuplicate(eventId, billerRef, "Duplicate eventId race on insert");
            return Map.of("ok", true, "status", "IGNORED_DUPLICATE");
        }

        return Map.of("ok", true, "status", eventStatus, "paymentId", view.id());
    }

    private void logIgnoredDuplicate(String eventId, String billerRef, String reason) {
        audit.record("BILLER", "topupnet-callback", "CALLBACK_IGNORED_DUPLICATE",
                "biller_callback_event", eventId, reason + " for " + billerRef);
        log.warn("Ignored duplicate TopUpNet callback eventId={} billerReference={} reason={}",
                eventId, billerRef, reason);
    }

    private void insertEvent(UUID paymentId, String eventId, String billerRef,
                             String outcome, String status) {
        jdbc.update(
                "INSERT INTO biller_callback_event "
                        + "(payment_id, event_id, biller_reference, outcome, status) "
                        + "VALUES (?, ?, ?, ?, ?)",
                paymentId, eventId, billerRef, outcome, status);
    }
}