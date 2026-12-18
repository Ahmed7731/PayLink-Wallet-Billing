package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.RealBillerGateway;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.paylink.payment.api.BillerAnswer;
import com.paylink.payment.api.BillerOutcome;
import com.paylink.payment.api.InquiryAnswer;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RealBillerGatewayBranchTest {

    private BillerAdapterFactory factory;
    private BillerAdapter adapter;
    private RealBillerGateway gateway;

    @BeforeEach
    void setUp() {
        factory = mock(BillerAdapterFactory.class);
        adapter = mock(BillerAdapter.class);
        gateway = new RealBillerGateway(factory, "http://localhost:8080/callback");
    }

    private BillerServiceView service(String code, ServiceType type) {
        BillerServiceView s = mock(BillerServiceView.class);
        when(s.billerCode()).thenReturn(code);
        when(s.serviceType()).thenReturn(type);
        return s;
    }

    // ---------- adapter code fallback ----------

    @Test
    void billerCodeIsTrimmedAndUpperCased() {
        BillerServiceView s = service(" electroco ", ServiceType.ELECTRICITY);
        when(factory.getAdapter("ELECTROCO")).thenReturn(adapter);
        when(adapter.inquiry(any())).thenReturn(InquiryResult.of("B-1", Money.of("10.00")));

        InquiryAnswer answer = gateway.inquire(s, "meterNumber=M-1", Money.ZERO);

        assertTrue(answer.found());
    }

    @Test
    void blankBillerCodeFallsBackToElectricityToElectroCo() {
        BillerServiceView s = service(" ", ServiceType.ELECTRICITY);
        when(factory.getAdapter("ELECTROCO")).thenReturn(adapter);
        when(adapter.inquiry(any())).thenReturn(InquiryResult.of("B-1", Money.of("10.00")));

        assertTrue(gateway.inquire(s, "meterNumber=M-1", Money.ZERO).found());
    }

    @Test
    void nullBillerCodeFallsBackToWaterToAquaCo() {
        BillerServiceView s = service(null, ServiceType.WATER);
        when(factory.getAdapter("AQUACO")).thenReturn(adapter);
        when(adapter.queryStatus("REF")).thenReturn(PaymentResult.confirmed("REF"));

        BillerAnswer answer = gateway.query(s, "REF");

        assertEquals(BillerOutcome.CONFIRMED, answer.outcome());
    }

    @Test
    void blankBillerCodeFallsBackToMobileToTopUpNet() {
        BillerServiceView s = service("", ServiceType.MOBILE);
        when(factory.getAdapter("TOPUPNET")).thenReturn(adapter);
        when(adapter.queryStatus("REF")).thenReturn(PaymentResult.unknown("REF"));

        BillerAnswer answer = gateway.query(s, "REF");

        assertEquals(BillerOutcome.UNKNOWN, answer.outcome());
    }

    @Test
    void nullServiceTypeFallsBackToBlankCodeAndFactoryFailure() {
        BillerServiceView s = service(null, null);
        when(factory.getAdapter("")).thenThrow(new ApiException(404, "BILLER_NOT_CONFIGURED", "No adapter"));

        InquiryAnswer answer = gateway.inquire(s, "", Money.ZERO);

        assertFalse(answer.found());
        assertEquals("No adapter", answer.reason());
    }

    @Test
    void unknownServiceTypeUsesItsNameAsAdapterCodeAndFails() {
        BillerServiceView s = service(null, ServiceType.INTERNET);
        when(factory.getAdapter("INTERNET")).thenThrow(new ApiException(404, "BILLER_NOT_CONFIGURED", "No internet"));

        BillerAnswer answer = gateway.query(s, "REF");

        assertEquals(BillerOutcome.UNKNOWN, answer.outcome());
        assertEquals("No internet", answer.reason());
    }

    // ---------- inquire ----------

    @Test
    void inquireReturnsNotFoundWhenAdapterThrows() {
        BillerServiceView s = service("ELECTROCO", ServiceType.ELECTRICITY);
        when(factory.getAdapter("ELECTROCO")).thenReturn(adapter);
        when(adapter.inquiry(any())).thenThrow(new RuntimeException("biller down"));

        InquiryAnswer answer = gateway.inquire(s, "meterNumber=M-1", Money.ZERO);

        assertFalse(answer.found());
        assertEquals("biller down", answer.reason());
    }

    @Test
    void inquireUsesGenericReasonWhenAdapterThrowsWithNullMessage() {
        BillerServiceView s = service("ELECTROCO", ServiceType.ELECTRICITY);
        when(factory.getAdapter("ELECTROCO")).thenReturn(adapter);
        when(adapter.inquiry(any())).thenThrow(new RuntimeException());

        InquiryAnswer answer = gateway.inquire(s, "meterNumber=M-1", Money.ZERO);

        assertFalse(answer.found());
        assertEquals("The biller inquiry failed", answer.reason());
    }

    @Test
    void inquireForMobilePassesRequestedAmountIntoAdapterInputs() {
        BillerServiceView s = service("TOPUPNET", ServiceType.MOBILE);
        when(factory.getAdapter("TOPUPNET")).thenReturn(adapter);
        when(adapter.inquiry(any())).thenReturn(InquiryResult.of("TU", Money.of("100.00")));

        gateway.inquire(s, "phoneNumber=01012345678", Money.of("100.00"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> captor = ArgumentCaptor.forClass(Map.class);
        org.mockito.Mockito.verify(adapter).inquiry(captor.capture());
        assertEquals("100.00", captor.getValue().get("amount"));
        assertEquals("01012345678", captor.getValue().get("phoneNumber"));
    }

    // ---------- pay ----------

    @Test
    void payFallsBackToBillerReferenceAndErrorCodeWhenAdapterReturnsNulls() {
        BillerServiceView s = service("ELECTROCO", ServiceType.ELECTRICITY);
        when(factory.getAdapter("ELECTROCO")).thenReturn(adapter);
        when(adapter.pay(any())).thenReturn(PaymentResult.refused(null, "ERR_X", null));

        BillerAnswer answer = gateway.pay(s, "PL-1", "meterNumber=M-1", Money.of("10.00"));

        assertEquals(BillerOutcome.REFUSED, answer.outcome());
        assertEquals("PL-1", answer.billerReference());
        assertEquals("ERR_X", answer.reason());
    }

    @Test
    void payPassesCallbackUrlForMobileAndNullForOtherTypes() {
        BillerServiceView mobile = service("TOPUPNET", ServiceType.MOBILE);
        when(factory.getAdapter("TOPUPNET")).thenReturn(adapter);
        when(adapter.pay(any())).thenReturn(PaymentResult.accepted("TU-1"));

        gateway.pay(mobile, "PL-1", "phoneNumber=010", Money.of("10.00"));

        ArgumentCaptor<BillerRequest> captor = ArgumentCaptor.forClass(BillerRequest.class);
        org.mockito.Mockito.verify(adapter).pay(captor.capture());
        assertEquals("http://localhost:8080/callback", captor.getValue().callbackUrl());

        BillerServiceView electricity = service("ELECTROCO", ServiceType.ELECTRICITY);
        when(factory.getAdapter("ELECTROCO")).thenReturn(adapter);
        when(adapter.pay(any())).thenReturn(PaymentResult.confirmed("EC-1"));
        gateway.pay(electricity, "PL-2", "meterNumber=M-1", Money.of("10.00"));

        ArgumentCaptor<BillerRequest> second = ArgumentCaptor.forClass(BillerRequest.class);
        org.mockito.Mockito.verify(adapter, org.mockito.Mockito.times(2)).pay(second.capture());
        assertNull(second.getValue().callbackUrl());
    }

    @Test
    void payMapsAcceptedToUnknown() {
        BillerServiceView s = service("TOPUPNET", ServiceType.MOBILE);
        when(factory.getAdapter("TOPUPNET")).thenReturn(adapter);
        when(adapter.pay(any())).thenReturn(PaymentResult.accepted("TU-1"));

        assertEquals(BillerOutcome.UNKNOWN,
                gateway.pay(s, "PL-1", "", Money.of("10.00")).outcome());
    }

    @Test
    void payUsesBillerReferenceFromResultWhenPresent() {
        BillerServiceView s = service("ELECTROCO", ServiceType.ELECTRICITY);
        when(factory.getAdapter("ELECTROCO")).thenReturn(adapter);
        when(adapter.pay(any())).thenReturn(PaymentResult.refused("B-REF", "E1", "refused reason"));

        BillerAnswer answer = gateway.pay(s, "PL-1", "", Money.of("10.00"));

        assertEquals("B-REF", answer.billerReference());
        assertEquals("refused reason", answer.reason());
    }

    // ---------- query ----------

    @Test
    void queryFallsBackToReferenceAndErrorCodeWhenResultHasNulls() {
        BillerServiceView s = service("ELECTROCO", ServiceType.ELECTRICITY);
        when(factory.getAdapter("ELECTROCO")).thenReturn(adapter);
        when(adapter.queryStatus("PL-REF")).thenReturn(PaymentResult.refused(null, "ERR_Q", null));

        BillerAnswer answer = gateway.query(s, "PL-REF");

        assertEquals(BillerOutcome.REFUSED, answer.outcome());
        assertEquals("PL-REF", answer.billerReference());
        assertEquals("ERR_Q", answer.reason());
    }

    // ---------- parseInputs branch coverage ----------

    @Test
    void nullAndBlankInputsAreHandled() {
        BillerServiceView s = service("ELECTROCO", ServiceType.ELECTRICITY);
        when(factory.getAdapter("ELECTROCO")).thenReturn(adapter);
        when(adapter.inquiry(any())).thenReturn(InquiryResult.of("B", Money.of("1.00")));

        gateway.inquire(s, null, Money.ZERO);
        gateway.inquire(s, "   ", Money.ZERO);

        org.mockito.Mockito.verify(adapter, org.mockito.Mockito.times(2)).inquiry(any());
    }

    @Test
    void inputPartsWithoutEqualsAreIgnored() {
        BillerServiceView s = service("ELECTROCO", ServiceType.ELECTRICITY);
        when(factory.getAdapter("ELECTROCO")).thenReturn(adapter);
        when(adapter.inquiry(any())).thenReturn(InquiryResult.of("B", Money.of("1.00")));

        gateway.inquire(s, "meterNumber=M-1;badpart;=nokey", Money.ZERO);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> captor = ArgumentCaptor.forClass(Map.class);
        org.mockito.Mockito.verify(adapter).inquiry(captor.capture());
        assertEquals(Map.of("meterNumber", "M-1"), captor.getValue());
    }
}