package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.biller.mock.AquaCoMockController;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AquaCoMockControllerTest {

    private AquaCoMockController mock;

    @BeforeEach
    void setUp() {
        mock = new AquaCoMockController(0, 0);
    }

    @Test
    void controlEndpointsSetStateAndReset() {
        mock.setFault(Map.of("mode", "error", "errorCode", "ERR_F", "count", 1, "target", "pay"));
        Map<String, Object> state = mock.state();
        assertEquals("error", state.get("mode"));
        assertEquals("pay", state.get("target"));

        mock.reset();
        assertEquals("normal", mock.state().get("mode"));
    }

    @Test
    void inquiryReturnsBillForAccountAndRejectsMissingAccount() throws InterruptedException {
        String okXml = mock.inquiry("<aqua:AccountNumber>W-1</aqua:AccountNumber>");
        assertTrue(okXml.contains("<aqua:BillId>AQ-7001</aqua:BillId>"));
        assertTrue(okXml.contains("<aqua:BillAmount>120.00</aqua:BillAmount>"));

        String missing = mock.inquiry("<request/>");
        assertTrue(missing.contains("ERR_ACCOUNT_REQUIRED"));
    }

    @Test
    void inquiryAppliesErrorAndDelayFaults() throws InterruptedException {
        mock.setFault(Map.of("mode", "error", "errorCode", "ERR_INQ", "count", 1, "target", "inquiry"));
        assertTrue(mock.inquiry("<aqua:AccountNumber>W-1</aqua:AccountNumber>").contains("ERR_INQ"));

        mock.reset();
        mock.setFault(Map.of("mode", "delay", "delayMs", 0, "count", 1, "target", "inquiry"));
        assertTrue(mock.inquiry("<aqua:AccountNumber>W-1</aqua:AccountNumber>").contains("AQ-7001"));
    }

    @Test
    void payValidatesFieldsAmountAndConfirms() throws InterruptedException {
        String valid = "<aqua:PaymentRequest>"
                + "<aqua:BillId>AQ-7001</aqua:BillId>"
                + "<aqua:Amount>120.00</aqua:Amount>"
                + "<aqua:PaymentReference>PAY-1</aqua:PaymentReference>"
                + "<aqua:IdempotencyKey>K-1</aqua:IdempotencyKey>"
                + "</aqua:PaymentRequest>";

        String ok = mock.pay(valid);
        assertTrue(ok.contains("<aqua:Status>confirmed</aqua:Status>"));
        assertTrue(ok.contains("AQ-7001-PAY-PAY-1"));

        assertTrue(mock.pay("<request/>").contains("ERR_INVALID_REQUEST"));

        String badAmount = "<aqua:BillId>AQ-7001</aqua:BillId><aqua:Amount>abc</aqua:Amount>"
                + "<aqua:PaymentReference>PAY-1</aqua:PaymentReference>"
                + "<aqua:IdempotencyKey>K-1</aqua:IdempotencyKey>";
        assertTrue(mock.pay(badAmount).contains("ERR_INVALID_AMOUNT"));

        String over = "<aqua:BillId>AQ-7001</aqua:BillId><aqua:Amount>150.00</aqua:Amount>"
                + "<aqua:PaymentReference>PAY-1</aqua:PaymentReference>"
                + "<aqua:IdempotencyKey>K-1</aqua:IdempotencyKey>";
        assertTrue(mock.pay(over).contains("ERR_AMOUNT_EXCEEDS_BILL"));
    }

    @Test
    void payAppliesRefuseErrorAndDelayFaults() throws InterruptedException {
        String valid = "<aqua:BillId>AQ-7001</aqua:BillId><aqua:Amount>120.00</aqua:Amount>"
                + "<aqua:PaymentReference>PAY-1</aqua:PaymentReference>"
                + "<aqua:IdempotencyKey>K-1</aqua:IdempotencyKey>";

        mock.setFault(Map.of("mode", "refuse", "errorCode", "ERR_REF", "count", 1, "target", "pay"));
        assertTrue(mock.pay(valid).contains("ERR_REF"));

        mock.reset();
        mock.setFault(Map.of("mode", "error", "errorCode", "ERR_PAY", "count", 1, "target", "pay"));
        assertTrue(mock.pay(valid).contains("ERR_PAY"));

        mock.reset();
        mock.setFault(Map.of("mode", "delay", "delayMs", 0, "count", 1, "target", "pay"));
        assertTrue(mock.pay(valid).contains("confirmed"));
    }

    @Test
    void statusHandlesBlankRefConfirmedAndFaults() throws InterruptedException {
        assertTrue(mock.status("<request/>").contains("<aqua:Status>unknown</aqua:Status>"));

        String withRef = "<aqua:BillerReference>REF-1</aqua:BillerReference>";
        String confirmed = mock.status(withRef);
        assertTrue(confirmed.contains("<aqua:Status>confirmed</aqua:Status>"));
        assertTrue(confirmed.contains("REF-1"));

        mock.setFault(Map.of("mode", "timeout", "count", 1, "target", "status"));
        assertTrue(mock.status(withRef).contains("<aqua:Status>unknown</aqua:Status>"));

        mock.reset();
        mock.setFault(Map.of("mode", "error", "errorCode", "ERR_ST", "count", 1, "target", "status"));
        assertTrue(mock.status(withRef).contains("ERR_ST"));

        mock.reset();
        mock.setFault(Map.of("mode", "delay", "delayMs", 0, "count", 1, "target", "status"));
        assertTrue(mock.status(withRef).contains("confirmed"));
    }
}