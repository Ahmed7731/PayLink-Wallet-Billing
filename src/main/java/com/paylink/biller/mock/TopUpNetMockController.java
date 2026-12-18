package com.paylink.biller.mock;

import com.paylink.biller.api.BillerRequest;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

/**
 * Controllable mock for TopUpNet: JSON, accepts first, calls back later.
 * The /topup endpoint corresponds to the "pay" target for fault injection.
 */
@RestController
@RequestMapping("/mock/topupnet")
public class TopUpNetMockController {

    public static final String MOCK_SECRET = "dev-secret";

    private final MockFaultState state = new MockFaultState();
    private final Map<String, String> topups = new ConcurrentHashMap<>();
    private final RestClient http = RestClient.create();

    @PostMapping("/__control/fault")
    public Map<String, Object> setFault(@RequestBody Map<String, Object> body) {
        String m = String.valueOf(body.getOrDefault("mode", "normal")).toUpperCase(Locale.ROOT);
        int delay = ((Number) body.getOrDefault("delayMs", 0)).intValue();
        String code = String.valueOf(body.getOrDefault("errorCode", "ERR_MOCK_FAULT"));
        int count = ((Number) body.getOrDefault("count", 1)).intValue();
        String target = String.valueOf(body.getOrDefault("target", "both"));
        state.set(MockFaultState.Mode.valueOf(m), delay, code, count, target);
        String cb = String.valueOf(body.getOrDefault("callback", "success")).toUpperCase(Locale.ROOT);
        int cbDelay = ((Number) body.getOrDefault("callbackDelayMs", 1000)).intValue();
        state.setCallback(MockFaultState.CallbackMode.valueOf(cb), cbDelay);
        return Map.of("ok", true);
    }

    @GetMapping("/__control/state")
    public Map<String, Object> state() {
        return Map.of(
                "mode", state.mode().name().toLowerCase(Locale.ROOT),
                "target", state.target(),
                "count", state.count(),
                "callback", state.callbackMode().name().toLowerCase(Locale.ROOT));
    }

    @PostMapping("/__control/reset")
    public Map<String, Object> reset() {
        state.reset();
        return Map.of("ok", true);
    }

    @PostMapping("/topup")
    public Map<String, Object> topup(@RequestBody BillerRequest req) throws InterruptedException {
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

        String ref = "TU-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase(Locale.ROOT);
        topups.put(req.idempotencyKey(), ref);
        if (req.callbackUrl() != null) {
            scheduleCallback(req.callbackUrl(), req, ref);
        }
        return Map.of("status", "accepted", "topupReference", ref);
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
        String ref = body.getOrDefault("billerReference", body.get("topupReference"));
        if (ref == null || ref.isBlank() || topups.values().stream().noneMatch(v -> v.equals(ref))) {
            return Map.of("status", "unknown");
        }
        return Map.of("status", "accepted", "billerReference", ref);
    }

    private void scheduleCallback(String url, BillerRequest req, String ref) {
        MockFaultState.CallbackMode mode = state.callbackMode();
        if (mode == MockFaultState.CallbackMode.NONE) {
            return;
        }
        new Thread(() -> {
            try {
                Thread.sleep(state.callbackDelayMs());
                String eventId = "EVT-" + UUID.randomUUID();
                Map<String, Object> payload = Map.of(
                        "eventId", eventId,
                        "topupReference", ref,
                        "paymentReference", req.paymentReference(),
                        "status", mode == MockFaultState.CallbackMode.FAILED ? "failed" : "success",
                        "idempotencyKey", req.idempotencyKey());
                send(url, payload);
                if (mode == MockFaultState.CallbackMode.DUPLICATE) {
                    Thread.sleep(500);
                    send(url, payload);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }).start();
    }

    private void send(String url, Map<String, Object> payload) {
        try {
            http.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Mock-Secret", MOCK_SECRET)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ignored) {
            // Mock does not retry; caller handles missing callback.
        }
    }
}