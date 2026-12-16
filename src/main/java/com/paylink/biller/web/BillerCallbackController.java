package com.paylink.biller.web;

import com.paylink.biller.api.CallbackPayload;
import com.paylink.biller.application.TopUpNetAdapter;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives TopUpNet callbacks (FR-14).
 * Verifies X-Mock-Secret (A5), checks duplicates by eventId, and records applied events
 * in biller_callback_event (V6). Duplicate events are ignored and returned as
 * IGNORED_DUPLICATE without a second financial effect (hard case 6).
 */
@RestController
@RequestMapping("/api/billers/topupnet")
public class BillerCallbackController {

    private final TopUpNetAdapter topUpNetAdapter;
    private final JdbcTemplate jdbc;

    public BillerCallbackController(TopUpNetAdapter topUpNetAdapter, JdbcTemplate jdbc) {
        this.topUpNetAdapter = topUpNetAdapter;
        this.jdbc = jdbc;
    }

    @PostMapping("/callback")
    public Map<String, Object> callback(
            @RequestHeader(value = "X-Mock-Secret", required = false) String secret,
            @RequestBody Map<String, Object> body) {

        if (body == null) {
            return Map.of("ok", false, "status", "IGNORED_INVALID");
        }

        String eventId = body.get("eventId") == null ? null : String.valueOf(body.get("eventId"));
        String billerRef = body.get("topupReference") != null
                ? String.valueOf(body.get("topupReference"))
                : (body.get("billerReference") == null ? "" : String.valueOf(body.get("billerReference")));
        String paymentRef = body.get("paymentReference") == null
                ? "" : String.valueOf(body.get("paymentReference"));
        String outcome = body.get("status") == null ? "" : String.valueOf(body.get("status"));
        String reason = body.get("reason") == null ? null : String.valueOf(body.get("reason"));

        if (eventId == null || eventId.isBlank() || billerRef == null || billerRef.isBlank()) {
            return Map.of("ok", false, "status", "IGNORED_INVALID");
        }

        CallbackPayload payload = new CallbackPayload(eventId, billerRef, paymentRef, outcome, reason, secret);

        // 1. Verify secret and normalize the outcome before any state or DB write.
        topUpNetAdapter.handleCallback(payload);

        // 2. Duplicate check by unique eventId. Duplicates have no financial effect.
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM biller_callback_event WHERE event_id = ?",
                Integer.class, eventId);
        if (count != null && count > 0) {
            return Map.of("ok", true, "status", "IGNORED_DUPLICATE");
        }

        // 3. Persist the applied event (received_at uses the DB default).
        jdbc.update(
                "INSERT INTO biller_callback_event (event_id, biller_reference, outcome, status) "
                        + "VALUES (?, ?, ?, ?)",
                eventId, billerRef, outcome, "APPLIED");

        return Map.of("ok", true, "status", "APPLIED");
    }
}