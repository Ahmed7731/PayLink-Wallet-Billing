package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.mock.ElectroCoMockController;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class ElectroCoMockControllerTest {

    private ElectroCoMockController mock;

    @BeforeEach
    void setUp() {
        mock = new ElectroCoMockController();
    }

    private String signed(String path, String body) {
        return ElectroCoAdapter.sign(
                ElectroCoAdapter.DEFAULT_SIGNING_SECRET, "POST", path, body);
    }

    @Test
    void controlEndpointsReadAndResetState() {
        Map<String, Object> faultResponse = mock.setFault(Map.of(
                "mode", "error", "errorCode", "ERR_MOCK", "count", 1, "target", "pay"));
        assertEquals(Boolean.TRUE, faultResponse.get("ok"));

        Map<String, Object> state = mock.state();
        assertEquals("error", state.get("mode"));
        assertEquals("pay", state.get("target"));
        assertEquals(1, state.get("count"));

        assertEquals(Boolean.TRUE, mock.reset().get("ok"));
        assertEquals("normal", mock.state().get("mode"));
    }

    @Test
    void inquiryRejectsMissingAndInvalidSignature() throws InterruptedException {
        String body = "{\"meter\":\"M-1001\"}";

        ResponseEntity<Map<String, Object>> noSig = mock.inquiry(body, null);
        assertEquals(401, noSig.getStatusCode().value());
        assertEquals("ERR_INVALID_SIGNATURE", noSig.getBody().get("errorCode"));

        ResponseEntity<Map<String, Object>> badSig = mock.inquiry(body, "wrong");
        assertEquals(401, badSig.getStatusCode().value());
    }

    @Test
    void inquiryRejectsInvalidJson() throws InterruptedException {
        String body = "not-json";
        ResponseEntity<Map<String, Object>> response =
                mock.inquiry(body, signed("/mock/electroco/v2/inquiry", body));

        assertEquals(400, response.getStatusCode().value());
        assertEquals("ERR_INVALID_JSON", response.getBody().get("errorCode"));
    }

    @Test
    void inquiryHandlesErrorFaultAndDelayFault() throws InterruptedException {
        String body = "{\"meter\":\"M-1001\"}";
        String sig = signed("/mock/electroco/v2/inquiry", body);

        mock.setFault(Map.of("mode", "error", "errorCode", "ERR_DOWN", "count", 1, "target", "inquiry"));
        ResponseEntity<Map<String, Object>> error = mock.inquiry(body, sig);
        assertEquals("ERR_DOWN", error.getBody().get("errorCode"));

        mock.reset();
        mock.setFault(Map.of("mode", "delay", "delayMs", 1, "count", 1, "target", "inquiry"));
        ResponseEntity<Map<String, Object>> delayed = mock.inquiry(body, sig);
        assertEquals("EC-9001", delayed.getBody().get("billRef"));
    }

    @Test
    void inquiryValidatesMeterAndReturnsBill() throws InterruptedException {
        String empty = "{}";
        ResponseEntity<Map<String, Object>> noMeter =
                mock.inquiry(empty, signed("/mock/electroco/v2/inquiry", empty));
        assertEquals("ERR_METER_REQUIRED", noMeter.getBody().get("errorCode"));

        String unknown = "{\"meter\":\"UNKNOWN\"}";
        ResponseEntity<Map<String, Object>> notFound =
                mock.inquiry(unknown, signed("/mock/electroco/v2/inquiry", unknown));
        assertEquals("ERR_METER_NOT_FOUND", notFound.getBody().get("errorCode"));

        String known = "{\"meter\":\"M-1001\"}";
        ResponseEntity<Map<String, Object>> ok =
                mock.inquiry(known, signed("/mock/electroco/v2/inquiry", known));
        assertEquals(200, ok.getStatusCode().value());
        assertEquals("EC-9001", ok.getBody().get("billRef"));
        assertEquals(35000L, ((Number) ok.getBody().get("billAmountPiasters")).longValue());
    }

    @Test
    void payRejectsInvalidJsonAndSignature() throws InterruptedException {
        String body = "bad";
        assertEquals(401, mock.pay(body, null).getStatusCode().value());

        String invalidJson = "{invalid";
        ResponseEntity<Map<String, Object>> badJson =
                mock.pay(invalidJson, signed("/mock/electroco/v2/pay", invalidJson));
        assertEquals(400, badJson.getStatusCode().value());
        assertEquals("ERR_INVALID_JSON", badJson.getBody().get("errorCode"));
    }
    @Test
    void statusRejectsInvalidJson() throws InterruptedException {
        String invalidJson = "{invalid";
        ResponseEntity<Map<String, Object>> bad =
                mock.status(invalidJson, signed("/mock/electroco/v2/status", invalidJson));

        assertEquals(400, bad.getStatusCode().value());
        assertEquals("ERR_INVALID_JSON", bad.getBody().get("errorCode"));
    }

    @Test
    void payHandlesErrorRefuseAndDelayFaults() throws InterruptedException {
        String body = "{\"billRef\":\"EC-9001\",\"paymentReference\":\"PAY-1\"}";
        String sig = signed("/mock/electroco/v2/pay", body);

        mock.setFault(Map.of("mode", "error", "errorCode", "ERR_FAULT", "count", 1, "target", "pay"));
        assertEquals("ERR_FAULT", mock.pay(body, sig).getBody().get("errorCode"));

        mock.reset();
        mock.setFault(Map.of("mode", "refuse", "errorCode", "ERR_AMOUNT_EXCEEDS_BILL",
                "count", 1, "target", "pay"));
        ResponseEntity<Map<String, Object>> refused = mock.pay(body, sig);
        assertEquals("refused", refused.getBody().get("status"));
        assertEquals("ERR_AMOUNT_EXCEEDS_BILL", refused.getBody().get("errorCode"));

        mock.reset();
        mock.setFault(Map.of("mode", "delay", "delayMs", 1, "count", 1, "target", "pay"));
        ResponseEntity<Map<String, Object>> delayed = mock.pay(body, sig);
        assertEquals("confirmed", delayed.getBody().get("status"));
    }

    @Test
    void payConfirmsWithDefaultsWhenOptionalFieldsMissing() throws InterruptedException {
        String body = "{}";
        ResponseEntity<Map<String, Object>> response =
                mock.pay(body, signed("/mock/electroco/v2/pay", body));

        assertEquals(200, response.getStatusCode().value());
        assertEquals("confirmed", response.getBody().get("status"));
        assertEquals("EC-9001-PAY-", response.getBody().get("billerReference"));
    }

    @Test
    void statusHandlesTimeoutErrorBlankRefAndConfirmed() throws InterruptedException {
        String body = "{\"billerReference\":\"EC-REF\"}";
        String sig = signed("/mock/electroco/v2/status", body);

        mock.setFault(Map.of("mode", "timeout", "count", 1, "target", "status"));
        assertEquals("unknown", mock.status(body, sig).getBody().get("status"));

        mock.reset();
        mock.setFault(Map.of("mode", "error", "errorCode", "ERR_STATUS", "count", 1, "target", "status"));
        assertEquals("ERR_STATUS", mock.status(body, sig).getBody().get("errorCode"));

        mock.reset();
        mock.setFault(Map.of("mode", "delay", "delayMs", 1, "count", 1, "target", "status"));
        ResponseEntity<Map<String, Object>> ok = mock.status(body, sig);
        assertEquals("confirmed", ok.getBody().get("status"));
        assertEquals("EC-REF", ok.getBody().get("billerReference"));

        String blank = "{}";
        ResponseEntity<Map<String, Object>> unknown =
                mock.status(blank, signed("/mock/electroco/v2/status", blank));
        assertEquals("unknown", unknown.getBody().get("status"));
    }

    @Test
    void statusRejectsBadJsonAndSignature() throws InterruptedException {
        String body = "bad";
        assertEquals(401, mock.status(body, null).getStatusCode().value());

        String json = "{}";
        ResponseEntity<Map<String, Object>> bad =
                mock.status(json, signed("/mock/electroco/v2/status", json));
        assertNotNull(bad.getBody());
        assertTrue(bad.getBody().containsKey("status"));
    }
}