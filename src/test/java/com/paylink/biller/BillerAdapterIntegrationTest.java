package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.AquaCoAdapter;
import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
import com.paylink.biller.mock.AquaCoMockController;
import com.paylink.biller.mock.ElectroCoMockController;
import com.paylink.biller.mock.TopUpNetMockController;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

/**
 * Adapter + factory integration tests that do not depend on port 8080 or on a running Spring Boot app.
 * A tiny in-process HTTP server on a random free port routes requests to the mock controller classes,
 * so this test is fast, isolated, and safe for CI and parallel runs.
 */
class BillerAdapterIntegrationTest {

    private static HttpServer server;
    private static String baseUrl;
    private static final RestClient HTTP = HttpClients.create(10);

    private static ElectroCoMockController electro;
    private static AquaCoMockController aqua;
    private static TopUpNetMockController topup;

    @BeforeAll
    static void startServer() throws IOException {
        electro = new ElectroCoMockController();
        aqua = new AquaCoMockController();
        topup = new TopUpNetMockController();

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());

        server.createContext("/mock/electroco/v2/inquiry", ex -> {
            String raw = readString(ex);
            String sig = ex.getRequestHeaders().getFirst("X-ElectroCo-Signature");
            writeJsonResponse(ex, safeElectroInquiry(raw, sig));
        });
        server.createContext("/mock/electroco/v2/pay", ex -> {
            String raw = readString(ex);
            String sig = ex.getRequestHeaders().getFirst("X-ElectroCo-Signature");
            writeJsonResponse(ex, safeElectroPay(raw, sig));
        });
        server.createContext("/mock/electroco/v2/status", ex -> {
            String raw = readString(ex);
            String sig = ex.getRequestHeaders().getFirst("X-ElectroCo-Signature");
            writeJsonResponse(ex, safeElectroStatus(raw, sig));
        });

        server.createContext("/mock/aquaco/inquiry", ex ->
                writeXml(ex, safeAquaInquiry(readString(ex))));
        server.createContext("/mock/aquaco/pay", ex ->
                writeXml(ex, safeAquaPay(readString(ex))));
        server.createContext("/mock/aquaco/status", ex ->
                writeXml(ex, safeAquaStatus(readString(ex))));

        server.createContext("/mock/topupnet/topup", ex ->
                writeJson(ex, toJson(safeTopup(readBillerRequest(ex)))));
        server.createContext("/mock/topupnet/status", ex ->
                writeJson(ex, toJson(safeTopupStatus(readJsonStringMap(ex)))));

        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void factoryReturnsCorrectAdapters() {
        BillerAdapterFactory factory = new BillerAdapterFactory(Map.of(
                "ELECTROCO", new ElectroCoAdapter(baseUrl, HTTP),
                "AQUACO", new AquaCoAdapter(baseUrl, HTTP),
                "TOPUPNET", new TopUpNetAdapter(baseUrl, "dev-secret", HTTP)
        ));

        assertEquals(ElectroCoAdapter.class, factory.getAdapter("ELECTROCO").getClass());
        assertEquals(AquaCoAdapter.class, factory.getAdapter("AQUACO").getClass());
        assertEquals(TopUpNetAdapter.class, factory.getAdapter("TOPUPNET").getClass());

        ApiException ex = assertThrows(ApiException.class, () -> factory.getAdapter("UNKNOWN"));
        assertEquals(404, ex.status());
        assertEquals("BILLER_NOT_CONFIGURED", ex.code());
    }

    @Test
    void electroCoInquiryAndPay() {
        BillerAdapter adapter = new ElectroCoAdapter(baseUrl, HTTP);
        InquiryResult inquiry = adapter.inquiry(Map.of("meterNumber", "M-1001"));
        assertNotNull(inquiry.billId());
        assertEquals(Money.of("350.00"), inquiry.billAmount());

        PaymentResult pay = adapter.pay(new BillerRequest(
                "PAY-INT-1", "K-INT-1", Money.of("350.00"), inquiry.billId(), null));
        assertEquals(BillerOutcome.CONFIRMED, pay.outcome());
        assertNotNull(pay.billerReference());
    }

    @Test
    void aquaCoInquiryAndOverpaymentRefusal() {
        BillerAdapter adapter = new AquaCoAdapter(baseUrl, HTTP);
        InquiryResult inquiry = adapter.inquiry(Map.of("AccountNumber", "W-2001"));
        assertEquals(Money.of("120.00"), inquiry.billAmount());

        PaymentResult ok = adapter.pay(new BillerRequest(
                "PAY-INT-2", "K-INT-2", Money.of("120.00"), inquiry.billId(), null));
        assertEquals(BillerOutcome.CONFIRMED, ok.outcome());

        PaymentResult refused = adapter.pay(new BillerRequest(
                "PAY-INT-3", "K-INT-3", Money.of("150.00"), inquiry.billId(), null));
        assertEquals(BillerOutcome.REFUSED, refused.outcome());
        assertEquals("ERR_AMOUNT_EXCEEDS_BILL", refused.errorCode());
    }

    @Test
    void topUpNetInquiryAndAccepted() {
        BillerAdapter adapter = new TopUpNetAdapter(baseUrl, "dev-secret", HTTP);
        InquiryResult inquiry = adapter.inquiry(Map.of("amount", "100.00"));
        assertEquals(Money.of("100.00"), inquiry.billAmount());

        PaymentResult accepted = adapter.pay(new BillerRequest(
                "PAY-INT-4", "K-INT-4", Money.of("100.00"), inquiry.billId(), null));
        assertEquals(BillerOutcome.ACCEPTED, accepted.outcome());
        assertNotNull(accepted.billerReference());
    }

    // --- tiny JSON/XML helpers so the test has no extra dependencies ---
    private static ResponseEntity<Map<String, Object>> safeElectroInquiry(String raw, String signature) {
        try {
            return electro.inquiry(raw, signature);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ResponseEntity.status(500).body(Map.of("errorCode", "ERR_INTERRUPTED"));
        }
    }

    private static ResponseEntity<Map<String, Object>> safeElectroPay(String raw, String signature) {
        try {
            return electro.pay(raw, signature);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ResponseEntity.status(500).body(Map.of("errorCode", "ERR_INTERRUPTED"));
        }
    }

    private static ResponseEntity<Map<String, Object>> safeElectroStatus(String raw, String signature) {
        try {
            return electro.status(raw, signature);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ResponseEntity.status(500).body(Map.of("errorCode", "ERR_INTERRUPTED"));
        }
    }
    private static String safeAquaInquiry(String xml) {
        try {
            return aqua.inquiry(xml);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "<aqua:Fault><aqua:ErrorCode>ERR_INTERRUPTED</aqua:ErrorCode></aqua:Fault>";
        }
    }

    private static String safeAquaPay(String xml) {
        try {
            return aqua.pay(xml);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "<aqua:Fault><aqua:ErrorCode>ERR_INTERRUPTED</aqua:ErrorCode></aqua:Fault>";
        }
    }

    private static String safeAquaStatus(String xml) {
        try {
            return aqua.status(xml);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "<aqua:Fault><aqua:ErrorCode>ERR_INTERRUPTED</aqua:ErrorCode></aqua:Fault>";
        }
    }

    private static Map<String, Object> safeTopup(BillerRequest req) {
        try {
            return topup.topup(req);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Map.of("errorCode", "ERR_INTERRUPTED");
        }
    }

    private static Map<String, Object> safeTopupStatus(Map<String, String> body) {
        try {
            return topup.status(body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Map.of("status", "unknown");
        }
    }
    private static String toJson(Object value) {
        if (value instanceof Map<?, ?> map) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append('"').append(e.getKey()).append("\":");
                Object v = e.getValue();
                if (v instanceof Number) {
                    sb.append(v);
                } else if (v == null) {
                    sb.append("null");
                } else {
                    sb.append('"').append(String.valueOf(v).replace("\"", "\\\"")).append('"');
                }
            }
            return sb.append('}').toString();
        }
        return "{}";
    }

    private static Map<String, String> readJsonStringMap(HttpExchange ex) throws IOException {
        return readJsonMap(ex);
    }

    private static Map<String, String> readJsonMap(HttpExchange ex) throws IOException {
        String body = readString(ex);
        java.util.Map<String, String> result = new java.util.LinkedHashMap<>();
        String trimmed = body.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
            for (String pair : trimmed.split(",")) {
                String[] kv = pair.split(":", 2);
                if (kv.length == 2) {
                    String k = kv[0].trim().replace("\"", "");
                    String v = kv[1].trim().replace("\"", "");
                    result.put(k, v);
                }
            }
        }
        return result;
    }

    private static BillerRequest readBillerRequest(HttpExchange ex) throws IOException {
        Map<String, String> m = readJsonMap(ex);
        String pr = m.getOrDefault("paymentReference", "PAY-X");
        String k = m.getOrDefault("idempotencyKey", "K-X");
        Money amt = Money.of(m.getOrDefault("amount", "0.00"));
        String billId = m.getOrDefault("billId", "B-1");
        return new BillerRequest(pr, k, amt, billId, null);
    }

    private static String readString(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void writeJson(HttpExchange ex, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void writeXml(HttpExchange ex, String xml) throws IOException {
        byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/xml");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
    private static void writeJsonResponse(HttpExchange ex, ResponseEntity<Map<String, Object>> response)
            throws IOException {
        Map<String, Object> body = response.getBody() == null ? Map.of() : response.getBody();
        writeJson(ex, toJson(body), response.getStatusCode().value());
    }

    private static void writeJson(HttpExchange ex, String json, int status) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}