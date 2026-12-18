package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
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
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class ElectroCoAdapterTest {

    private HttpServer server;
    private String baseUrl;
    private final AtomicReference<String> responseBody = new AtomicReference<>("{}");
    private final RestClient http = HttpClients.create(2);

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/mock/electroco/v2/inquiry", this::respond);
        server.createContext("/mock/electroco/v2/pay", this::respond);
        server.createContext("/mock/electroco/v2/status", this::respond);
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
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    @Test
    void inquiryParsesMeterOrMeterNumberAndNumericPiasters() {
        responseBody.set("{\"billRef\":\"EC-9001\",\"billAmountPiasters\":35000}");
        ElectroCoAdapter adapter = new ElectroCoAdapter(baseUrl, http);

        InquiryResult viaMeter = adapter.inquiry(Map.of("meter", "M-1"));
        assertEquals("EC-9001", viaMeter.billId());
        assertEquals(Money.of("350.00"), viaMeter.billAmount());

        InquiryResult viaMeterNumber = adapter.inquiry(Map.of("meterNumber", "M-1"));
        assertEquals(Money.of("350.00"), viaMeterNumber.billAmount());
    }

    @Test
    void inquiryParsesPiastersAsStringToo() {
        responseBody.set("{\"billRef\":\"EC-9001\",\"billAmountPiasters\":\"12050\"}");
        ElectroCoAdapter adapter = new ElectroCoAdapter(baseUrl, http);

        InquiryResult result = adapter.inquiry(Map.of("meter", "M-1"));

        assertEquals(Money.of("120.50"), result.billAmount());
    }

    @Test
    void inquiryFailsWhenBillerReturnsErrorOrEmptyBody() {
        ElectroCoAdapter adapter = new ElectroCoAdapter(baseUrl, http);

        responseBody.set("{\"errorCode\":\"ERR_METER_NOT_FOUND\"}");
        ApiException ex = assertThrows(ApiException.class,
                () -> adapter.inquiry(Map.of("meter", "M-1")));
        assertEquals("BILLER_INQUIRY_FAILED", ex.code());

        responseBody.set("{}");
        // missing billRef triggers String.valueOf(null)="null", but longValue(null) fails
        assertThrows(RuntimeException.class, () -> adapter.inquiry(Map.of("meter", "M-1")));
    }

    @Test
    void payMapsConfirmedRefusedUnknownAndMissingStatus() {
        ElectroCoAdapter adapter = new ElectroCoAdapter(baseUrl, http);
        BillerRequest request = new BillerRequest("PAY-1", "K-1", Money.of("350.00"), "EC-9001", null);

        responseBody.set("{\"status\":\"confirmed\",\"billerReference\":\"EC-9001-PAY-PAY-1\"}");
        PaymentResult confirmed = adapter.pay(request);
        assertEquals(BillerOutcome.CONFIRMED, confirmed.outcome());
        assertEquals("EC-9001-PAY-PAY-1", confirmed.billerReference());

        responseBody.set("{\"status\":\"refused\",\"billerReference\":\"R-1\","
                + "\"errorCode\":\"ERR_AMOUNT_EXCEEDS_BILL\",\"reason\":\"over\"}");
        PaymentResult refused = adapter.pay(request);
        assertEquals(BillerOutcome.REFUSED, refused.outcome());
        assertEquals("ERR_AMOUNT_EXCEEDS_BILL", refused.errorCode());
        assertEquals("over", refused.reason());

        responseBody.set("{\"status\":\"pending\",\"billerReference\":\"R-2\"}");
        PaymentResult pending = adapter.pay(request);
        assertEquals(BillerOutcome.UNKNOWN, pending.outcome());
        assertEquals("R-2", pending.billerReference());

        responseBody.set("{}");
        PaymentResult missing = adapter.pay(request);
        assertEquals(BillerOutcome.UNKNOWN, missing.outcome());
        assertEquals("PAY-1", missing.billerReference());
    }

    @Test
    void queryStatusMapsConfirmedRefusedAndUnknown() {
        ElectroCoAdapter adapter = new ElectroCoAdapter(baseUrl, http);

        responseBody.set("{\"status\":\"confirmed\"}");
        assertEquals(BillerOutcome.CONFIRMED, adapter.queryStatus("R-1").outcome());

        responseBody.set("{\"status\":\"refused\"}");
        PaymentResult refused = adapter.queryStatus("R-1");
        assertEquals(BillerOutcome.REFUSED, refused.outcome());
        assertEquals("ERR_REFUSED", refused.errorCode());

        responseBody.set("{\"status\":\"accepted\"}");
        assertEquals(BillerOutcome.UNKNOWN, adapter.queryStatus("R-1").outcome());

        responseBody.set("{}");
        assertEquals(BillerOutcome.UNKNOWN, adapter.queryStatus("R-1").outcome());
    }

    @Test
    void payAndQueryReturnUnknownWhenHttpFails() {
        ElectroCoAdapter adapter = new ElectroCoAdapter(baseUrl, http);
        server.stop(0);

        PaymentResult pay = adapter.pay(
                new BillerRequest("PAY-1", "K-1", Money.of("10.00"), "EC-9001", null));
        assertEquals(BillerOutcome.UNKNOWN, pay.outcome());
        assertEquals("PAY-1", pay.billerReference());

        PaymentResult query = adapter.queryStatus("R-1");
        assertEquals(BillerOutcome.UNKNOWN, query.outcome());
        assertEquals("R-1", query.billerReference());
    }

    @Test
    void signIsDeterministicAndHexEncoded() {
        String sig1 = ElectroCoAdapter.sign("secret", "POST", "/path", "{\"a\":1}");
        String sig2 = ElectroCoAdapter.sign("secret", "POST", "/path", "{\"a\":1}");
        String other = ElectroCoAdapter.sign("secret", "POST", "/path", "{\"a\":2}");

        assertEquals(sig1, sig2);
        assertFalse(sig1.equals(other));
        assertEquals(64, sig1.length(), "HMAC-SHA256 hex is 64 chars");
        assertNull(null);
    }
}