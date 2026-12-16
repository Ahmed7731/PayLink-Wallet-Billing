package com.paylink.biller.mock;

import com.paylink.biller.api.BillerRequest;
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
        String m = String.valueOf(body.getOrDefault("mode", "normal")).toUpperCase();
        int delay = ((Number) body.getOrDefault("delayMs", 0)).intValue();
        String code = String.valueOf(body.getOrDefault("errorCode", "ERR_MOCK_FAULT"));
        int count = ((Number) body.getOrDefault("count", 1)).intValue();
        state.set(MockFaultState.Mode.valueOf(m), delay, code, count);
        String cb = String.valueOf(body.getOrDefault("callback", "success")).toUpperCase();
        int cbDelay = ((Number) body.getOrDefault("callbackDelayMs", 1000)).intValue();
        state.setCallback(MockFaultState.CallbackMode.valueOf(cb), cbDelay);
        return Map.of("ok", true);
    }

    @GetMapping("/__control/state")
    public Map<String, Object> state() {
        return Map.of("mode", state.mode().name().toLowerCase(),
                "callback", state.callbackMode().name().toLowerCase());
    }

    @PostMapping("/__control/reset")
    public Map<String, Object> reset() {
        state.reset();
        return Map.of("ok", true);
    }

    @PostMapping("/topup")
    public Map<String, Object> topup(@RequestBody BillerRequest req) {
        String ref = "TU-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        topups.put(req.idempotencyKey(), ref);
        if (req.callbackUrl() != null) {
            scheduleCallback(req.callbackUrl(), req, ref);
        }
        return Map.of("status", "accepted", "topupReference", ref);
    }

    @PostMapping("/status")
    public Map<String, Object> status(@RequestBody Map<String, String> body) {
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