package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.AquaCoAdapter;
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

class AquaCoAdapterTest {

    private HttpServer server;
    private String baseUrl;
    private final AtomicReference<String> xmlResponse = new AtomicReference<>("");
    private final RestClient http = HttpClients.create(2);

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/mock/aquaco/inquiry", this::respondXml);
        server.createContext("/mock/aquaco/pay", this::respondXml);
        server.createContext("/mock/aquaco/status", this::respondXml);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void respondXml(HttpExchange exchange) throws IOException {
        exchange.getRequestBody().readAllBytes();
        String xml = xmlResponse.get();
        byte[] bytes = xml == null ? new byte[0] : xml.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/xml");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    @Test
    void inquiryParsesXmlAndAcceptsCaseInsensitiveAccountNumber() {
        xmlResponse.set("<aqua:InquiryResponse><aqua:BillId>AQ-1</aqua:BillId>"
                + "<aqua:BillAmount>120.00</aqua:BillAmount></aqua:InquiryResponse>");
        AquaCoAdapter adapter = new AquaCoAdapter(baseUrl, http);

        InquiryResult result = adapter.inquiry(Map.of("accountNumber", "W-1"));

        assertEquals("AQ-1", result.billId());
        assertEquals(Money.of("120.00"), result.billAmount());
    }

    @Test
    void inquiryFailsWhenBillIdOrAmountIsMissing() {
        AquaCoAdapter adapter = new AquaCoAdapter(baseUrl, http);

        xmlResponse.set("<aqua:InquiryResponse></aqua:InquiryResponse>");
        ApiException noId = assertThrows(ApiException.class,
                () -> adapter.inquiry(Map.of("AccountNumber", "W-1")));
        assertEquals("BILLER_INQUIRY_FAILED", noId.code());

        xmlResponse.set("<aqua:InquiryResponse><aqua:BillId>AQ-1</aqua:BillId></aqua:InquiryResponse>");
        ApiException noAmount = assertThrows(ApiException.class,
                () -> adapter.inquiry(Map.of("AccountNumber", "W-1")));
        assertEquals("BILLER_INQUIRY_FAILED", noAmount.code());
    }

    @Test
    void payMapsConfirmedRefusedAndUnknown() {
        AquaCoAdapter adapter = new AquaCoAdapter(baseUrl, http);
        BillerRequest request = new BillerRequest("PAY-1", "K-1", Money.of("100.00"), "AQ-1", null);

        xmlResponse.set("<aqua:PaymentResponse><aqua:Status>confirmed</aqua:Status>"
                + "<aqua:BillerReference>REF-1</aqua:BillerReference></aqua:PaymentResponse>");
        PaymentResult confirmed = adapter.pay(request);
        assertEquals(BillerOutcome.CONFIRMED, confirmed.outcome());
        assertEquals("REF-1", confirmed.billerReference());

        xmlResponse.set("<aqua:PaymentResponse><aqua:Status>refused</aqua:Status>"
                + "<aqua:BillerReference>REF-2</aqua:BillerReference>"
                + "<aqua:ErrorCode>ERR_AMOUNT_EXCEEDS_BILL</aqua:ErrorCode>"
                + "<aqua:Reason>over</aqua:Reason></aqua:PaymentResponse>");
        PaymentResult refused = adapter.pay(request);
        assertEquals(BillerOutcome.REFUSED, refused.outcome());
        assertEquals("ERR_AMOUNT_EXCEEDS_BILL", refused.errorCode());
        assertEquals("over", refused.reason());

        xmlResponse.set("<aqua:PaymentResponse><aqua:Status>pending</aqua:Status>"
                + "<aqua:BillerReference>REF-3</aqua:BillerReference></aqua:PaymentResponse>");
        PaymentResult pending = adapter.pay(request);
        assertEquals(BillerOutcome.UNKNOWN, pending.outcome());
        assertEquals("REF-3", pending.billerReference());

        xmlResponse.set("<aqua:PaymentResponse></aqua:PaymentResponse>");
        PaymentResult noStatus = adapter.pay(request);
        assertEquals(BillerOutcome.UNKNOWN, noStatus.outcome());
        assertNull(noStatus.billerReference());
    }

    @Test
    void queryStatusMapsConfirmedRefusedAndUnknown() {
        AquaCoAdapter adapter = new AquaCoAdapter(baseUrl, http);

        xmlResponse.set("<aqua:StatusResponse><aqua:Status>confirmed</aqua:Status></aqua:StatusResponse>");
        assertEquals(BillerOutcome.CONFIRMED, adapter.queryStatus("REF-1").outcome());

        xmlResponse.set("<aqua:StatusResponse><aqua:Status>refused</aqua:Status></aqua:StatusResponse>");
        PaymentResult refused = adapter.queryStatus("REF-1");
        assertEquals(BillerOutcome.REFUSED, refused.outcome());
        assertEquals("ERR_REFUSED", refused.errorCode());

        xmlResponse.set("<aqua:StatusResponse><aqua:Status>pending</aqua:Status></aqua:StatusResponse>");
        assertEquals(BillerOutcome.UNKNOWN, adapter.queryStatus("REF-1").outcome());

        xmlResponse.set("");
        assertEquals(BillerOutcome.UNKNOWN, adapter.queryStatus("REF-1").outcome());
    }

    @Test
    void payAndQueryReturnUnknownWhenHttpFails() {
        AquaCoAdapter adapter = new AquaCoAdapter(baseUrl, http);
        server.stop(0);

        PaymentResult pay = adapter.pay(
                new BillerRequest("PAY-1", "K-1", Money.of("10.00"), "AQ-1", null));
        assertEquals(BillerOutcome.UNKNOWN, pay.outcome());
        assertEquals("PAY-1", pay.billerReference());

        PaymentResult query = adapter.queryStatus("REF-1");
        assertEquals(BillerOutcome.UNKNOWN, query.outcome());
        assertEquals("REF-1", query.billerReference());
    }
}