package com.paylink.payment;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.common.Money;
import com.paylink.fraud.api.FraudResult;
import com.paylink.payment.api.InitiatePaymentCommand;
import com.paylink.payment.api.InquiryCommand;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import com.paylink.support.PaymentFixture;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Hard case 1 of the brief: the same request twice must give the same payment and one charge (FR-10, decision D-08).
 */
class PaymentIdempotencyTest {

    private PaymentFixture fixture;
    private AccountView sara;
    private BillerServiceView service;

    @BeforeEach
    void setUp() {
        fixture = new PaymentFixture();
        sara = fixture.customer("1000.00");
        service = fixture.electricityService();
    }

    private String inquire() {
        return fixture.payments.inquire(new InquiryCommand(sara.id(), service.id(), Map.of("meterNumber",
                "12345678"), Money.ZERO, "sara")).inquiryReference();
    }

    private PaymentView pay(String key, String inquiryReference) {
        return fixture.payments.pay(new InitiatePaymentCommand(sara.id(), null, inquiryReference, key, "sara"));
    }

    @Test
    void theSameKeyReturnsTheFirstPaymentAndCallsTheBillerOnce() {
        String inquiry = inquire();

        PaymentView first = pay("key-1", inquiry);
        PaymentView again = pay("key-1", inquiry);

        assertEquals(first.id(), again.id());
        assertEquals(first.reference(), again.reference());
        assertEquals(PaymentStatus.COMPLETED, again.status());
        assertEquals(1, fixture.billers.payments, "the biller must be called once");
        assertEquals(Money.of("647.50"), fixture.available(sara));
        assertEquals(4, fixture.payments.history(first.id()).size(),
                "the history must not grow when the request is repeated");
    }

    @Test
    void aCompletedPaymentCanBeReplayedAfterTheInquiryExpires() {
        String inquiry = inquire();
        PaymentView first = pay("key-expiry", inquiry);
        fixture.clock.advance(Duration.ofDays(1));

        assertEquals(first.id(), pay("key-expiry", inquiry).id());
        assertEquals(1, fixture.billers.payments);
        assertEquals(Money.of("647.50"), fixture.available(sara));
    }

    @Test
    void aRepeatedRequestDoesNotMoveMoneyAgain() {
        String inquiry = inquire();
        pay("key-1", inquiry);
        Money afterFirst = fixture.available(sara);

        pay("key-1", inquiry);

        assertEquals(afterFirst, fixture.available(sara));
        assertEquals(Money.of("2.50"), fixture.feeIncome());
        assertEquals(1, fixture.events.types().size());
    }

    @Test
    void aRepeatedRejectedPaymentReturnsTheSameRejection() {
        AccountView poor = fixture.customer("300.00");
        String inquiry = fixture.payments.inquire(new InquiryCommand(poor.id(), service.id(),
                Map.of("meterNumber", "12345678"), Money.ZERO, "sara")).inquiryReference();

        PaymentView first = fixture.payments.pay(new InitiatePaymentCommand(poor.id(), null, inquiry, "key-poor",
                "sara"));
        PaymentView again = fixture.payments.pay(new InitiatePaymentCommand(poor.id(), null, inquiry, "key-poor",
                "sara"));

        assertEquals(PaymentStatus.REJECTED, first.status());
        assertEquals(first.id(), again.id());
        assertEquals(Money.of("300.00"), fixture.available(poor));
    }

    @Test
    void theSameKeyWithOtherPaymentDetailsIsRefused() {
        String firstInquiry = inquire();
        pay("key-1", firstInquiry);
        fixture.billers.billAmount = Money.of("100.00");
        String secondInquiry = inquire();

        assertApiError(409, "IDEMPOTENCY_KEY_CONFLICT", () -> pay("key-1", secondInquiry));
        assertEquals(Money.of("647.50"), fixture.available(sara));
    }

    @Test
    void twoDifferentKeysCreateTwoPayments() {
        PaymentView first = pay("key-1", inquire());
        PaymentView second = pay("key-2", inquire());

        assertNotEquals(first.id(), second.id());
        assertEquals(2, fixture.billers.payments);
        assertEquals(Money.of("295.00"), fixture.available(sara));
    }

    @Test
    void aPaymentWithoutAKeyIsRefused() {
        String inquiry = inquire();

        assertApiError(400, "IDEMPOTENCY_KEY_REQUIRED", () -> pay("  ", inquiry));
        assertEquals(0, fixture.billers.payments);
    }

    @Test
    void aKeyThatIsTooLongIsRefused() {
        String inquiry = inquire();
        String longKey = "k".repeat(101);

        assertApiError(400, "IDEMPOTENCY_KEY_TOO_LONG", () -> pay(longKey, inquiry));
    }

    @Test
    void aFraudRejectionIsStoredSoARepeatedRequestSeesIt() {
        fixture.fraud = context -> FraudResult.rejected("VELOCITY_LIMIT", "Too many payments");
        String inquiry = inquire();

        PaymentView first = pay("key-1", inquiry);
        PaymentView again = pay("key-1", inquiry);

        assertEquals(PaymentStatus.REJECTED, first.status());
        assertEquals("Too many payments", again.failureReason());
        assertTrue(fixture.payments.history(first.id()).size() >= 2);
    }

    @Test
    void aCustomerCannotPayTheInquiryOfAnotherCustomer() {
        AccountView other = fixture.customer("1000.00");
        String inquiry = inquire();

        assertApiError(409, "INQUIRY_NOT_YOURS", () -> fixture.payments.pay(
                new InitiatePaymentCommand(other.id(), null, inquiry, "key-other", "sara")));
    }
}
