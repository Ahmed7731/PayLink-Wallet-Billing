package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.CallbackPayload;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.web.BillerCallbackController;
import com.paylink.common.ApiException;
import com.paylink.common.audit.AuditRecorder;
import com.paylink.payment.api.BillerCallbackCommand;
import com.paylink.payment.api.PaymentService;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

class BillerCallbackControllerTest {

    private TopUpNetAdapter adapter;
    private PaymentService paymentService;
    private JdbcTemplate jdbc;
    private AuditRecorder audit;
    private BillerCallbackController controller;

    @BeforeEach
    void setUp() {
        adapter = mock(TopUpNetAdapter.class);
        paymentService = mock(PaymentService.class);
        jdbc = mock(JdbcTemplate.class);
        audit = mock(AuditRecorder.class);
        controller = new BillerCallbackController(adapter, paymentService, jdbc, audit);
    }

    private Map<String, Object> body(String eventId, String billerRef, String status, String reason) {
        Map<String, Object> m = new java.util.HashMap<>();
        m.put("eventId", eventId);
        m.put("topupReference", billerRef);
        m.put("paymentReference", "PAY-1");
        m.put("status", status);
        if (reason != null) {
            m.put("reason", reason);
        }
        return m;
    }

    private PaymentView view(UUID id) {
        return new PaymentView(id, "PL-1", UUID.randomUUID(), null, 1L, null, "TU-1",
                com.paylink.common.Money.of("100.00"), com.paylink.common.Money.ZERO,
                com.paylink.common.Money.of("100.00"), PaymentStatus.COMPLETED, null,
                Instant.now(), Instant.now());
    }

    @Test
    void nullBodyIsIgnoredInvalid() {
        assertEquals("IGNORED_INVALID", controller.callback("secret", null).get("status"));
        verify(adapter, never()).handleCallback(any());
    }

    @Test
    void missingEventIdOrReferenceIsIgnoredInvalid() {
        assertEquals("IGNORED_INVALID",
                controller.callback("secret", body(null, "TU-1", "success", null)).get("status"));
        assertEquals("IGNORED_INVALID",
                controller.callback("secret", body("EVT-1", " ", "success", null)).get("status"));
    }

    @Test
    void unknownOutcomeFromAdapterIsIgnoredInvalid() {
        when(adapter.handleCallback(any())).thenReturn(PaymentResult.unknown("TU-1"));

        assertEquals("IGNORED_INVALID",
                controller.callback("secret", body("EVT-1", "TU-1", "pending", null)).get("status"));
    }

    @Test
    void duplicateEventIdInDatabaseIsIgnoredDuplicate() {
        when(adapter.handleCallback(any())).thenReturn(PaymentResult.confirmed("TU-1"));
        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), eq(Integer.class), eq("EVT-1")))
                .thenReturn(1);

        Map<String, Object> response = controller.callback("secret", body("EVT-1", "TU-1", "success", null));

        assertEquals("IGNORED_DUPLICATE", response.get("status"));
        verify(audit).record(eq("BILLER"), eq("topupnet-callback"),
                eq("CALLBACK_IGNORED_DUPLICATE"), eq("biller_callback_event"), eq("EVT-1"), anyString());
    }

    @Test
    void callbackForFinalPaymentIsIgnoredDuplicateAndStored() {
        when(adapter.handleCallback(any())).thenReturn(PaymentResult.confirmed("TU-1"));
        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), eq(Integer.class), eq("EVT-1")))
                .thenReturn(0);
        when(jdbc.queryForList(contains("SELECT status FROM payment"), eq(String.class), eq("TU-1")))
                .thenReturn(List.of("COMPLETED"));
        PaymentView completed = view(UUID.randomUUID());
        when(paymentService.applyCallback(any())).thenReturn(completed);
        doReturn(1).when(jdbc).update(anyString(), any(Object[].class));

        Map<String, Object> response = controller.callback("secret", body("EVT-1", "TU-1", "success", null));

        assertEquals("IGNORED_DUPLICATE", response.get("status"));
        verify(jdbc).update(contains("INSERT INTO biller_callback_event"), any(Object[].class));
    }

    @Test
    void unmatchedCallbackRecordsEventAndRethrows() {
        when(adapter.handleCallback(any())).thenReturn(PaymentResult.confirmed("TU-1"));
        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), eq(Integer.class), eq("EVT-1")))
                .thenReturn(0);
        when(paymentService.applyCallback(any()))
                .thenThrow(ApiException.notFound("CALLBACK_NOT_MATCHED", "no payment"));
        doReturn(1).when(jdbc).update(anyString(), any(Object[].class));

        assertThrows(ApiException.class,
                () -> controller.callback("secret", body("EVT-1", "TU-1", "success", null)));

        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(contains("INSERT INTO biller_callback_event"), args.capture());
        assertEquals("RECEIVED", args.getValue()[4]);
        verify(audit).record(eq("BILLER"), eq("topupnet-callback"), eq("CALLBACK_UNMATCHED"),
                eq("biller_callback_event"), eq("EVT-1"), anyString());
    }

    @Test
    void duplicateRaceOnInsertIsIgnoredDuplicate() {
        when(adapter.handleCallback(any())).thenReturn(PaymentResult.confirmed("TU-1"));
        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), eq(Integer.class), eq("EVT-1")))
                .thenReturn(0);
        when(jdbc.queryForList(contains("SELECT status FROM payment"), eq(String.class), eq("TU-1")))
                .thenReturn(List.of("UNKNOWN"));
        when(paymentService.applyCallback(any())).thenReturn(view(UUID.randomUUID()));
        doThrow(new DuplicateKeyException("race")).when(jdbc).update(anyString(), any(Object[].class));

        Map<String, Object> response = controller.callback("secret", body("EVT-1", "TU-1", "success", null));

        assertEquals("IGNORED_DUPLICATE", response.get("status"));
    }

    @Test
    void appliedCallbackReturnsPaymentIdAndStatusApplied() {
        when(adapter.handleCallback(any())).thenReturn(PaymentResult.confirmed("TU-1"));
        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), eq(Integer.class), eq("EVT-1")))
                .thenReturn(0);
        when(jdbc.queryForList(contains("SELECT status FROM payment"), eq(String.class), eq("TU-1")))
                .thenReturn(List.of("UNKNOWN"));
        PaymentView completed = view(UUID.randomUUID());
        when(paymentService.applyCallback(any())).thenReturn(completed);
        doReturn(1).when(jdbc).update(anyString(), any(Object[].class));

        Map<String, Object> response = controller.callback("secret", body("EVT-1", "TU-1", "success", null));

        assertEquals("APPLIED", response.get("status"));
        assertEquals(completed.id(), response.get("paymentId"));
    }

    @Test
    void refusedOutcomeFromAdapterIsApplied() {
        when(adapter.handleCallback(any())).thenReturn(PaymentResult.refused("TU-1", "ERR", "failed"));
        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), eq(Integer.class), eq("EVT-1")))
                .thenReturn(0);
        when(jdbc.queryForList(contains("SELECT status FROM payment"), eq(String.class), eq("TU-1")))
                .thenReturn(List.of("UNKNOWN"));
        when(paymentService.applyCallback(any())).thenReturn(view(UUID.randomUUID()));
        doReturn(1).when(jdbc).update(anyString(), any(Object[].class));

        Map<String, Object> response = controller.callback(
                "secret", body("EVT-1", "TU-1", "failed", "biller refused"));

        assertEquals("APPLIED", response.get("status"));
        ArgumentCaptor<BillerCallbackCommand> command =
                ArgumentCaptor.forClass(BillerCallbackCommand.class);
        verify(paymentService).applyCallback(command.capture());
        assertEquals("REFUSED", command.getValue().outcome());
        assertEquals("biller refused", command.getValue().reason());
    }
}