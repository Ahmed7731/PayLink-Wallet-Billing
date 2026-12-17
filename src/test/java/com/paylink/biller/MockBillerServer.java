package com.paylink.biller;

import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.mock.AquaCoMockController;
import com.paylink.biller.mock.ElectroCoMockController;
import com.paylink.biller.mock.TopUpNetMockController;
import com.paylink.common.Money;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Random-port HTTP server that routes requests to the three mock biller controllers.
 * Used by JUnit integration tests so they do not depend on port 8080 or a running Spring Boot app.
 */
class MockBillerServer {

    private final HttpServer server;
    private final ExecutorService executor;
    private final String baseUrl;
    private final ElectroCoMockController electro;
    private final AquaCoMockController aqua;
    private final TopUpNetMockController topup;

    MockBillerServer(ElectroCoMockController electro,
                     AquaCoMockController aqua,
                     TopUpNetMockController topup) {
        this.electro = electro;
        this.aqua = aqua;
        this.topup = topup;
        try {
            this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException("Could not start mock biller server", e);
        }
        this.executor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });
        server.setExecutor(executor);

        server.createContext("/mock/electroco/inquiry", ex ->
                writeJson(ex, toJson(safeElectroInquiry(readJsonMap(ex)))));
        server.createContext("/mock/electroco/pay", ex ->
                writeJson(ex, toJson(safeElectroPay(readBillerRequest(ex)))));
        server.createContext("/mock/electroco/status", ex ->
                writeJson(ex, toJson(safeElectroStatus(readJsonMap(ex)))));

        server.createContext("/mock/aquaco/inquiry", ex ->
                writeXml(ex, safeAquaInquiry(readString(ex))));
        server.createContext("/mock/aquaco/pay", ex ->
                writeXml(ex, safeAquaPay(readString(ex))));
        server.createContext("/mock/aquaco/status", ex ->
                writeXml(ex, safeAquaStatus(readString(ex))));

        server.createContext("/mock/topupnet/topup", ex ->
                writeJson(ex, toJson(safeTopup(readBillerRequest(ex)))));
        server.createContext("/mock/topupnet/status", ex ->
                writeJson(ex, toJson(safeTopupStatus(readJsonMap(ex)))));

        server.start();
        this.baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    String baseUrl() {
        return baseUrl;
    }

    ElectroCoMockController electro() {
        return electro;
    }

    AquaCoMockController aqua() {
        return aqua;
    }

    TopUpNetMockController topup() {
        return topup;
    }

    void stop() {
        server.stop(0);
        executor.shutdownNow();
    }

    private Map<String, Object> safeElectroInquiry(Map<String, String> body) {
        try {
            return electro.inquiry(body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Map.of("errorCode", "ERR_INTERRUPTED");
        }
    }

    private Map<String, Object> safeElectroPay(BillerRequest req) {
        try {
            return electro.pay(req);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Map.of("errorCode", "ERR_INTERRUPTED");
        }
    }

    private Map<String, Object> safeElectroStatus(Map<String, String> body) {
        try {
            return electro.status(body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Map.of("status", "unknown");
        }
    }

    private String safeAquaInquiry(String xml) {
        try {
            return aqua.inquiry(xml);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "<aqua:Fault><aqua:ErrorCode>ERR_INTERRUPTED</aqua:ErrorCode></aqua:Fault>";
        }
    }

    private String safeAquaPay(String xml) {
        try {
            return aqua.pay(xml);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "<aqua:Fault><aqua:ErrorCode>ERR_INTERRUPTED</aqua:ErrorCode></aqua:Fault>";
        }
    }

    private String safeAquaStatus(String xml) {
        try {
            return aqua.status(xml);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "<aqua:Fault><aqua:ErrorCode>ERR_INTERRUPTED</aqua:ErrorCode></aqua:Fault>";
        }
    }

    private Map<String, Object> safeTopup(BillerRequest req) {
        try {
            return topup.topup(req);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Map.of("errorCode", "ERR_INTERRUPTED");
        }
    }

    private Map<String, Object> safeTopupStatus(Map<String, String> body) {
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

    private static Map<String, String> readJsonMap(HttpExchange ex) throws IOException {
        String body = readString(ex);
        Map<String, String> result = new LinkedHashMap<>();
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
        String cb = m.get("callbackUrl");
        if (cb != null && (cb.isBlank() || "null".equals(cb))) {
            cb = null;
        }
        return new BillerRequest(pr, k, amt, billId, cb);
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
}