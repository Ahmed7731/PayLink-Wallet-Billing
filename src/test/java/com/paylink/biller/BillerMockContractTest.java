package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.CallbackPayload;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
import com.paylink.biller.mock.AquaCoMockController;
import com.paylink.biller.mock.ElectroCoMockController;
import com.paylink.biller.mock.TopUpNetMockController;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import com.paylink.biller.application.ElectroCoAdapter;

class BillerMockContractTest {

    @Test
    void electroCoInquiryWorksAndCanFault() throws InterruptedException {
        ElectroCoMockController mock = new ElectroCoMockController();

        String inquiryJson = "{\"meter\":\"M-1001\"}";
        String inquirySig = ElectroCoAdapter.sign(
                ElectroCoAdapter.DEFAULT_SIGNING_SECRET, "POST",
                "/mock/electroco/v2/inquiry", inquiryJson);
        Map<String, Object> ok = mock.inquiry(inquiryJson, inquirySig).getBody();
        assertNotNull(ok);
        assertEquals(35000L, ((Number) ok.get("billAmountPiasters")).longValue());
        assertEquals("EC-9001", ok.get("billRef"));

        mock.setFault(Map.of("mode", "refuse", "count", 1));
        String payJson = "{\"billRef\":\"EC-9001\",\"amountPiasters\":35000,"
                + "\"paymentReference\":\"PAY-1\",\"idempotencyKey\":\"K-1\"}";
        String paySig = ElectroCoAdapter.sign(
                ElectroCoAdapter.DEFAULT_SIGNING_SECRET, "POST",
                "/mock/electroco/v2/pay", payJson);
        Map<String, Object> refused = mock.pay(payJson, paySig).getBody();
        assertNotNull(refused);
        assertEquals("refused", refused.get("status"));
    }

    @Test
    void aquaCoAcceptsXmlAndRefusesAmountAboveBill() throws Exception {
        AquaCoMockController mock = new AquaCoMockController();

        String okXml = "<aqua:PaymentRequest xmlns:aqua=\"urn:aquaco:v1\">"
                + "<aqua:BillId>AQ-7001</aqua:BillId>"
                + "<aqua:Amount>120.00</aqua:Amount>"
                + "<aqua:PaymentReference>PAY-2</aqua:PaymentReference>"
                + "<aqua:IdempotencyKey>K-2</aqua:IdempotencyKey>"
                + "</aqua:PaymentRequest>";
        String ok = mock.pay(okXml);
        assertTrue(ok.contains("<aqua:Status>confirmed</aqua:Status>"));

        String overXml = "<aqua:PaymentRequest xmlns:aqua=\"urn:aquaco:v1\">"
                + "<aqua:BillId>AQ-7001</aqua:BillId>"
                + "<aqua:Amount>150.00</aqua:Amount>"
                + "<aqua:PaymentReference>PAY-3</aqua:PaymentReference>"
                + "<aqua:IdempotencyKey>K-3</aqua:IdempotencyKey>"
                + "</aqua:PaymentRequest>";
        String refused = mock.pay(overXml);
        assertTrue(refused.contains("ERR_AMOUNT_EXCEEDS_BILL"));
    }

    @Test
    void topUpNetAcceptsAndStatusAcceptsBillerReference() throws Exception {
        TopUpNetMockController mock = new TopUpNetMockController();
        Map<String, Object> topup = mock.topup(
                new BillerRequest("PAY-TU-1", "K-TU-1", Money.of("100.00"), "TU", null));
        String ref = String.valueOf(topup.get("topupReference"));
        assertEquals("accepted", topup.get("status"));

        Map<String, Object> status = mock.status(Map.of("billerReference", ref));
        assertEquals("accepted", status.get("status"));
        assertEquals("unknown", mock.status(null).get("status"));
    }

    @Test
    void callbackSecretIsVerifiedAndOutcomeNormalized() {
        TopUpNetAdapter adapter = new TopUpNetAdapter(
                "http://localhost:8080", "dev-secret", HttpClients.create(10));

        CallbackPayload good = new CallbackPayload(
                "EVT-1", "TU-1", "PAY-1", "success", null, "dev-secret");
        assertEquals("CONFIRMED", adapter.handleCallback(good).outcome().name());

        CallbackPayload failed = new CallbackPayload(
                "EVT-2", "TU-1", "PAY-1", "failed", "biller refused", "dev-secret");
        assertEquals("REFUSED", adapter.handleCallback(failed).outcome().name());

        CallbackPayload badSecret = new CallbackPayload(
                "EVT-3", "TU-1", "PAY-1", "success", null, "wrong-secret");
        ApiException ex = assertThrows(ApiException.class, () -> adapter.handleCallback(badSecret));
        assertEquals(409, ex.status());
        assertEquals("INVALID_CALLBACK_SECRET", ex.code());
    }
}