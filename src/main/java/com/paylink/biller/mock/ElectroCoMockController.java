package com.paylink.biller.mock;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paylink.biller.application.ElectroCoAdapter;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controllable mock for ElectroCo v2: new field names (meter, billRef), piasters amounts,
 * and every v2 request must carry a valid X-ElectroCo-Signature.
 * Fault control endpoints (/__control/...) stay unchanged for test fault injection.
 */
@RestController
@RequestMapping("/mock/electroco")
public class ElectroCoMockController {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Value("${paylink.biller.electroco.signing-secret:electroco-v2-signing-secret}")
    private String signingSecret = "electroco-v2-signing-secret";

    private final MockFaultState state = new MockFaultState();
    private final Map<String, Long> bills = new ConcurrentHashMap<>();

    public ElectroCoMockController() {
        bills.put("M-1001", 35000L);
    }

    @PostMapping("/__control/fault")
    public Map<String, Object> setFault(@RequestBody Map<String, Object> body) {
        String m = String.valueOf(body.getOrDefault("mode", "normal")).toUpperCase(Locale.ROOT);
        int delay = ((Number) body.getOrDefault("delayMs", 0)).intValue();
        String code = String.valueOf(body.getOrDefault("errorCode", "ERR_MOCK_FAULT"));
        int count = ((Number) body.getOrDefault("count", 1)).intValue();
        String target = String.valueOf(body.getOrDefault("target", "both"));
        state.set(MockFaultState.Mode.valueOf(m), delay, code, count, target);
        return Map.of("ok", true);
    }

    @GetMapping("/__control/state")
    public Map<String, Object> state() {
        return Map.of("mode", state.mode().name().toLowerCase(Locale.ROOT),
                "delay_ms", state.delayMs(), "target", state.target(), "count", state.count());
    }

    @PostMapping("/__control/reset")
    public Map<String, Object> reset() {
        state.reset();
        return Map.of("ok", true);
    }

    @PostMapping("/v2/inquiry")
    public ResponseEntity<Map<String, Object>> inquiry(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-ElectroCo-Signature", required = false) String signature)
            throws InterruptedException {
        if (!verify("/mock/electroco/v2/inquiry", rawBody, signature)) {
            return invalidSignature();
        }
        Map<String, Object> body;
        try {
            body = JSON.readValue(rawBody, Map.class);
        } catch (JsonProcessingException e) {
            return ResponseEntity.badRequest().body(Map.of("errorCode", "ERR_INVALID_JSON",
                    "reason", "Invalid JSON body"));
        }
        MockFaultState.AppliedFault fault = state.applyToRequest("inquiry");
        if (fault.mode() == MockFaultState.Mode.TIMEOUT) {
            Thread.sleep(11_000);
            return ResponseEntity.ok(Map.of("errorCode", "ERR_TIMEOUT"));
        }
        if (fault.mode() == MockFaultState.Mode.DELAY) {
            Thread.sleep(fault.delayMs());
        }
        if (fault.mode() == MockFaultState.Mode.ERROR) {
            return ResponseEntity.ok(Map.of("errorCode", fault.errorCode()));
        }
        Object meterObj = body.get("meter");
        String meter = meterObj == null ? null : String.valueOf(meterObj);
        if (meter == null || meter.isBlank()) {
            return ResponseEntity.ok(Map.of("errorCode", "ERR_METER_REQUIRED",
                    "reason", "meter is required"));
        }
        Long amount = bills.get(meter);
        if (amount == null) {
            return ResponseEntity.ok(Map.of("errorCode", "ERR_METER_NOT_FOUND",
                    "reason", "meter not found"));
        }
        return ResponseEntity.ok(Map.of("billRef", "EC-9001", "billAmountPiasters", amount));
    }

    @PostMapping("/v2/pay")
    public ResponseEntity<Map<String, Object>> pay(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-ElectroCo-Signature", required = false) String signature)
            throws InterruptedException {
        if (!verify("/mock/electroco/v2/pay", rawBody, signature)) {
            return invalidSignature();
        }
        Map<String, Object> body;
        try {
            body = JSON.readValue(rawBody, Map.class);
        } catch (JsonProcessingException e) {
            return ResponseEntity.badRequest().body(Map.of("errorCode", "ERR_INVALID_JSON",
                    "reason", "Invalid JSON body"));
        }
        MockFaultState.AppliedFault fault = state.applyToRequest("pay");
        if (fault.mode() == MockFaultState.Mode.TIMEOUT) {
            Thread.sleep(11_000);
            return ResponseEntity.ok(Map.of("errorCode", "ERR_TIMEOUT"));
        }
        if (fault.mode() == MockFaultState.Mode.DELAY) {
            Thread.sleep(fault.delayMs());
        }
        if (fault.mode() == MockFaultState.Mode.ERROR) {
            return ResponseEntity.ok(Map.of("errorCode", fault.errorCode()));
        }
        if (fault.mode() == MockFaultState.Mode.REFUSE) {
            return ResponseEntity.ok(Map.of("status", "refused",
                    "errorCode", fault.errorCode(), "reason", "mock refusal"));
        }
        Object billRefObj = body.get("billRef");
        String billRef = billRefObj == null ? "EC-9001" : String.valueOf(billRefObj);
        Object paymentRefObj = body.get("paymentReference");
        String paymentRef = paymentRefObj == null ? "" : String.valueOf(paymentRefObj);
        return ResponseEntity.ok(Map.of("status", "confirmed",
                "billerReference", billRef + "-PAY-" + paymentRef));
    }

    @PostMapping("/v2/status")
    public ResponseEntity<Map<String, Object>> status(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-ElectroCo-Signature", required = false) String signature)
            throws InterruptedException {
        if (!verify("/mock/electroco/v2/status", rawBody, signature)) {
            return invalidSignature();
        }
        Map<String, Object> body;
        try {
            body = JSON.readValue(rawBody, Map.class);
        } catch (JsonProcessingException e) {
            return ResponseEntity.badRequest().body(Map.of("errorCode", "ERR_INVALID_JSON",
                    "reason", "Invalid JSON body"));
        }
        MockFaultState.AppliedFault fault = state.applyToRequest("status");
        if (fault.mode() == MockFaultState.Mode.TIMEOUT) {
            return ResponseEntity.ok(Map.of("status", "unknown"));
        }
        if (fault.mode() == MockFaultState.Mode.DELAY) {
            Thread.sleep(fault.delayMs());
        }
        if (fault.mode() == MockFaultState.Mode.ERROR) {
            return ResponseEntity.ok(Map.of("errorCode", fault.errorCode()));
        }
        Object refObj = body.get("billerReference");
        String ref = refObj == null ? "" : String.valueOf(refObj);
        if (ref.isBlank()) {
            return ResponseEntity.ok(Map.of("status", "unknown"));
        }
        return ResponseEntity.ok(Map.of("status", "confirmed", "billerReference", ref));
    }

    private boolean verify(String path, String rawBody, String signature) {
        if (signature == null || signature.isBlank()) {
            return false;
        }
        String expected = ElectroCoAdapter.sign(signingSecret, "POST", path, rawBody);
        return expected.equalsIgnoreCase(signature);
    }

    private static ResponseEntity<Map<String, Object>> invalidSignature() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                "errorCode", "ERR_INVALID_SIGNATURE",
                "reason", "Invalid ElectroCo v2 signature"));
    }
}