package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.mock.TopUpNetMockController;
import com.paylink.common.Money;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TopUpNetMockControllerTest {

    private TopUpNetMockController mock;

    @BeforeEach
    void setUp() {
        mock = new TopUpNetMockController();
        // no asynchronous callback by default in these tests
        mock.setFault(Map.of("mode", "normal", "callback", "NONE", "callbackDelayMs", 0));
    }

    @Test
    void controlEndpointsUpdateState() {
        mock.setFault(Map.of("mode", "error", "errorCode", "ERR_T", "count", 1, "target", "pay",
                "callback", "FAILED", "callbackDelayMs", 5));
        Map<String, Object> state = mock.state();
        assertEquals("error", state.get("mode"));
        assertEquals("pay", state.get("target"));
        assertEquals("failed", state.get("callback"));

        mock.reset();
        Map<String, Object> resetState = mock.state();
        assertEquals("normal", resetState.get("mode"));
        assertEquals("success", resetState.get("callback"));
    }

    @Test
    void topupAcceptsAndReturnsReference() throws InterruptedException {
        BillerRequest request = new BillerRequest("PAY-1", "K-1", Money.of("100.00"), "B-1", null);

        Map<String, Object> response = mock.topup(request);

        assertEquals("accepted", response.get("status"));
        assertNotNull(response.get("topupReference"));
        assertTrue(String.valueOf(response.get("topupReference")).startsWith("TU-"));
    }

    @Test
    void topupAppliesErrorRefuseAndDelayFaults() throws InterruptedException {
        BillerRequest request = new BillerRequest("PAY-1", "K-1", Money.of("100.00"), "B-1", null);

        mock.setFault(Map.of("mode", "error", "errorCode", "ERR_TOP", "count", 1, "target", "pay",
                "callback", "NONE", "callbackDelayMs", 0));
        assertEquals("ERR_TOP", mock.topup(request).get("errorCode"));

        mock.reset();
        mock.setFault(Map.of("mode", "refuse", "errorCode", "ERR_REFUSE", "count", 1, "target", "pay",
                "callback", "NONE", "callbackDelayMs", 0));
        Map<String, Object> refused = mock.topup(request);
        assertEquals("refused", refused.get("status"));
        assertEquals("ERR_REFUSE", refused.get("errorCode"));

        mock.reset();
        mock.setFault(Map.of("mode", "delay", "delayMs", 0, "count", 1, "target", "pay",
                "callback", "NONE", "callbackDelayMs", 0));
        assertEquals("accepted", mock.topup(request).get("status"));
    }

    @Test
    void statusHandlesNullUnknownRefAndAcceptedRef() throws InterruptedException {
        assertEquals("unknown", mock.status(null).get("status"));
        assertEquals("unknown", mock.status(Map.of()).get("status"));
        assertEquals("unknown", mock.status(Map.of("billerReference", "TU-NONE")).get("status"));

        BillerRequest request = new BillerRequest("PAY-1", "K-1", Money.of("100.00"), "B-1", null);
        String ref = String.valueOf(mock.topup(request).get("topupReference"));

        Map<String, Object> accepted = mock.status(Map.of("billerReference", ref));
        assertEquals("accepted", accepted.get("status"));
        assertEquals(ref, accepted.get("billerReference"));
    }

    @Test
    void statusAppliesTimeoutErrorAndDelayFaults() throws InterruptedException {
        mock.setFault(Map.of("mode", "timeout", "count", 1, "target", "status",
                "callback", "NONE", "callbackDelayMs", 0));
        assertEquals("unknown", mock.status(Map.of("billerReference", "TU-1")).get("status"));

        mock.reset();
        mock.setFault(Map.of("mode", "error", "errorCode", "ERR_ST", "count", 1, "target", "status",
                "callback", "NONE", "callbackDelayMs", 0));
        assertEquals("ERR_ST", mock.status(Map.of("billerReference", "TU-1")).get("errorCode"));

        mock.reset();
        mock.setFault(Map.of("mode", "delay", "delayMs", 0, "count", 1, "target", "status",
                "callback", "NONE", "callbackDelayMs", 0));
        assertEquals("unknown", mock.status(Map.of("billerReference", "TU-NONE")).get("status"));
    }
}