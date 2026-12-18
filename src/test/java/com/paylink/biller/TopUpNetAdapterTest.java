package com.paylink.biller;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.CallbackPayload;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
import com.paylink.common.Money;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class TopUpNetAdapterTest {

    private HttpServer server;
    private String baseUrl;
    private final AtomicReference<String> responseBody = new AtomicReference<>("{}");
    private final AtomicInteger responseStatus = new AtomicInteger(200);
    private final RestClient http = HttpClients.create(2);

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/mock/topupnet/topup", this::respond);
        server.createContext("/mock/topupnet/status", this::respond);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void respond(HttpExchange exchange) throws IOException {
        exchange.getRequestBody().readAllBytes();
        byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(responseStatus.get(), bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    @Test
    void inquiryValidatesAmountAndReturnsResult() {
        TopUpNetAdapter adapter = new TopUpNetAdapter(baseUrl, "dev-secret", http);

        assertApiError(400, "INVALID_AMOUNT", () -> adapter.inquiry(Map.of()));
        assertApiError(400, "INVALID_AMOUNT", () -> adapter.inquiry(Map.of("amount", " ")));
        assertApiError(400, "INVALID_AMOUNT", () -> adapter.inquiry(Map.of("amount", "0.00")));
        assertApiError(400, "INVALID_AMOUNT", () -> adapter.inquiry(Map.of("amount", "-10.00")));
        assertApiError(400, "INVALID_AMOUNT", () -> adapter.inquiry(Map.of("amount", "abc")));

        InquiryResult result = adapter.inquiry(Map.of("amount", "100.00"));

        assertEquals("TU-INQUIRY", result.billId());
        assertEquals(Money.of("100.00"), result.billAmount());
    }

    @Test
    void payMapsAcceptedUnknownAndUnexpectedStatuses() {
        TopUpNetAdapter adapter = new TopUpNetAdapter(baseUrl, "dev-secret", http);
        BillerRequest request = new BillerRequest("PAY-1", "K-1", Money.of("100.00"), "B-1", null);

        responseBody.set("{\"status\":\"accepted\",\"topupReference\":\"TU-900\"}");
        PaymentResult accepted = adapter.pay(request);
        assertEquals(BillerOutcome.ACCEPTED, accepted.outcome());
        assertEquals("TU-900", accepted.billerReference());

        responseBody.set("{\"status\":\"pending\",\"topupReference\":\"TU-901\"}");
        PaymentResult pending = adapter.pay(request);
        assertEquals(BillerOutcome.UNKNOWN, pending.outcome());
        assertEquals("TU-901", pending.billerReference());

        responseBody.set("{}");
        PaymentResult noStatus = adapter.pay(request);
        assertEquals(BillerOutcome.UNKNOWN, noStatus.outcome());
        assertNull(noStatus.billerReference());
    }

    @Test
    void payReturnsUnknownWhenBrokerCannotBeReached() {
        TopUpNetAdapter adapter = new TopUpNetAdapter(baseUrl, "dev-secret", http);
        server.stop(0);

        PaymentResult result = adapter.pay(
                new BillerRequest("PAY-2", "K-2", Money.of("50.00"), "B-2", null));

        assertEquals(BillerOutcome.UNKNOWN, result.outcome());
        assertEquals("PAY-2", result.billerReference());
    }

    @Test
    void queryStatusMapsConfirmedRefusedAndUnknown() {
        TopUpNetAdapter adapter = new TopUpNetAdapter(baseUrl, "dev-secret", http);

        responseBody.set("{\"status\":\"confirmed\"}");
        assertEquals(BillerOutcome.CONFIRMED, adapter.queryStatus("TU-1").outcome());

        responseBody.set("{\"status\":\"refused\"}");
        PaymentResult refused = adapter.queryStatus("TU-1");
        assertEquals(BillerOutcome.REFUSED, refused.outcome());
        assertEquals("ERR_REFUSED", refused.errorCode());

        responseBody.set("{\"status\":\"accepted\"}");
        assertEquals(BillerOutcome.UNKNOWN, adapter.queryStatus("TU-1").outcome());

        responseBody.set("{}");
        assertEquals(BillerOutcome.UNKNOWN, adapter.queryStatus("TU-1").outcome());
    }

    @Test
    void queryStatusReturnsUnknownWhenBrokerIsDown() {
        TopUpNetAdapter adapter = new TopUpNetAdapter(baseUrl, "dev-secret", http);
        server.stop(0);

        PaymentResult result = adapter.queryStatus("TU-2");

        assertEquals(BillerOutcome.UNKNOWN, result.outcome());
        assertEquals("TU-2", result.billerReference());
    }

    @Test
    void handleCallbackVerifiesSecretAndNormalizesAllOutcomes() {
        TopUpNetAdapter adapter = new TopUpNetAdapter("http://localhost:8080", "dev-secret", null);

        CallbackPayload badSecret = new CallbackPayload(
                "EVT-0", "TU-1", "PAY-1", "success", null, "wrong");
        assertApiError(409, "INVALID_CALLBACK_SECRET", () -> adapter.handleCallback(badSecret));

        PaymentResult noOutcome = adapter.handleCallback(
                new CallbackPayload("EVT-1", "TU-1", "PAY-1", null, null, "dev-secret"));
        assertEquals(BillerOutcome.UNKNOWN, noOutcome.outcome());

        PaymentResult success = adapter.handleCallback(
                new CallbackPayload("EVT-2", "TU-1", "PAY-1", "SUCCESS", null, "dev-secret"));
        assertEquals(BillerOutcome.CONFIRMED, success.outcome());

        PaymentResult failed = adapter.handleCallback(
                new CallbackPayload("EVT-3", "TU-1", "PAY-1", "failed", "biller refused", "dev-secret"));
        assertEquals(BillerOutcome.REFUSED, failed.outcome());
        assertEquals("biller refused", failed.reason());

        PaymentResult other = adapter.handleCallback(
                new CallbackPayload("EVT-4", "TU-1", "PAY-1", "pending", null, "dev-secret"));
        assertEquals(BillerOutcome.UNKNOWN, other.outcome());
        assertTrue(other.billerReference().equals("TU-1"));
    }
}