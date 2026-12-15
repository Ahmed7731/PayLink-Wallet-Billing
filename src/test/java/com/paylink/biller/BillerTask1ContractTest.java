package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerOutcome;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.CallbackPayload;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.StubBillerAdapter;
import com.paylink.biller.infrastructure.money.WireMoney;
import com.paylink.common.Money;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BillerTask1ContractTest {

    @Test
    void wireMoneyFormatsExactTwoDecimalStrings() {
        assertEquals("350.00", WireMoney.toWire(Money.of("350")));
        assertEquals("350.01", WireMoney.toWire(Money.of("350.005")));
        assertEquals(Money.of("120.00"), WireMoney.fromWire("120.00"));
        assertEquals(Money.of("120.00"), WireMoney.fromWire("120"));
    }

    @Test
    void stubImplementsTheInterfaceAndThrows() {
        BillerAdapter adapter = new StubBillerAdapter();
        BillerRequest request = new BillerRequest("PAY-1", "key-1", Money.of("100.00"), "BILL-1", null);

        assertThrows(UnsupportedOperationException.class, () -> adapter.inquiry(Map.of()));
        assertThrows(UnsupportedOperationException.class, () -> adapter.pay(request));
        assertThrows(UnsupportedOperationException.class, () -> adapter.queryStatus("REF-1"));
    }

    @Test
    void resultFactoriesAndValidationMatchTheContract() {
        InquiryResult inquiry = InquiryResult.of("EC-9001", Money.of("350.00"));
        assertEquals("EC-9001", inquiry.billId());
        assertEquals(Money.of("350.00"), inquiry.billAmount());
        assertEquals(Money.CURRENCY, inquiry.currency());

        assertEquals(BillerOutcome.CONFIRMED, PaymentResult.confirmed("R1").outcome());
        assertEquals(BillerOutcome.REFUSED, PaymentResult.refused("R1", "ERR", "no").outcome());
        assertEquals(BillerOutcome.ACCEPTED, PaymentResult.accepted("R1").outcome());
        assertEquals(BillerOutcome.UNKNOWN, PaymentResult.unknown("R1").outcome());

        CallbackPayload callback = new CallbackPayload("EVT-1", "TU-0001", "PAY-1", "success", null, "dev-secret");
        assertEquals("EVT-1", callback.eventId());
    }
}