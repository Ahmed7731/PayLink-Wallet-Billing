package com.paylink.biller.mock;

import com.paylink.biller.api.BillerRequest;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controllable mock for ElectroCo: REST/JSON, fast, fault-injectable.
 */
@RestController
@RequestMapping("/mock/electroco")
public class ElectroCoMockController {

    private final MockFaultState state = new MockFaultState();
    private final Map<String, String> bills = new ConcurrentHashMap<>();

    public ElectroCoMockController() {
        bills.put("M-1001", "350.00");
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
        return Map.of(
                "mode", state.mode().name().toLowerCase(Locale.ROOT),
                "delay_ms", state.delayMs(),
                "target", state.target(),
                "count", state.count());
    }

    @PostMapping("/__control/reset")
    public Map<String, Object> reset() {
        state.reset();
        return Map.of("ok", true);
    }

    @PostMapping("/inquiry")
    public Map<String, Object> inquiry(@RequestBody Map<String, String> body) throws InterruptedException {
        MockFaultState.AppliedFault fault = state.applyToRequest("inquiry");
        if (fault.mode() == MockFaultState.Mode.TIMEOUT) {
            Thread.sleep(11_000);
            return Map.of("errorCode", "ERR_TIMEOUT");
        }
        if (fault.mode() == MockFaultState.Mode.DELAY) {
            Thread.sleep(fault.delayMs());
        }
        if (fault.mode() == MockFaultState.Mode.ERROR) {
            return Map.of("errorCode", fault.errorCode());
        }
        String meter = body.get("meterNumber");
        if (meter == null || !bills.containsKey(meter)) {
            return Map.of("errorCode", "ERR_METER_NOT_FOUND", "reason", "meter not found");
        }
        return Map.of("billId", "EC-9001", "billAmount", bills.get(meter), "currency", "EGP");
    }

    @PostMapping("/pay")
    public Map<String, Object> pay(@RequestBody BillerRequest req) throws InterruptedException {
        MockFaultState.AppliedFault fault = state.applyToRequest("pay");
        if (fault.mode() == MockFaultState.Mode.TIMEOUT) {
            Thread.sleep(11_000);
            return Map.of("errorCode", "ERR_TIMEOUT");
        }
        if (fault.mode() == MockFaultState.Mode.DELAY) {
            Thread.sleep(fault.delayMs());
        }
        if (fault.mode() == MockFaultState.Mode.ERROR) {
            return Map.of("errorCode", fault.errorCode());
        }
        if (fault.mode() == MockFaultState.Mode.REFUSE) {
            return Map.of("status", "refused", "errorCode", fault.errorCode(), "reason", "mock refusal");
        }
        return Map.of("status", "confirmed",
                "billerReference", req.billId() + "-PAY-" + req.paymentReference());
    }

    @PostMapping("/status")
    public Map<String, Object> status(@RequestBody Map<String, String> body) throws InterruptedException {
        MockFaultState.AppliedFault fault = state.applyToRequest("status");
        if (fault.mode() == MockFaultState.Mode.TIMEOUT) {
            return Map.of("status", "unknown");
        }
        if (fault.mode() == MockFaultState.Mode.DELAY) {
            Thread.sleep(fault.delayMs());
        }
        if (fault.mode() == MockFaultState.Mode.ERROR) {
            return Map.of("errorCode", fault.errorCode());
        }
        if (body == null) {
            return Map.of("status", "unknown");
        }
        String ref = body.get("billerReference");
        if (ref == null || ref.isBlank()) {
            return Map.of("status", "unknown");
        }
        return Map.of("status", "confirmed", "billerReference", ref);
    }
}