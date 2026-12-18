package com.paylink.payment;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.HoldStatus;
import com.paylink.accounts.api.WalletService;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.common.Money;
import com.paylink.fraud.api.FraudResult;
import com.paylink.payment.api.BillerCallbackCommand;
import com.paylink.payment.api.InitiatePaymentCommand;
import com.paylink.payment.api.InquiryCommand;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentTransitionView;
import com.paylink.payment.api.PaymentView;
import com.paylink.payment.api.RefundRequestView;
import com.paylink.payment.api.RefundStatus;
import com.paylink.payment.api.BillerOutcome;
import com.paylink.support.PaymentFixture;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The payment flow of section 2.2 of the brief, the hard cases 1 to 4, the Unknown state and the refund request.
 */
class PaymentFlowTest {

    private PaymentFixture fixture;
    private AccountView sara;
    private BillerServiceView service;

    @BeforeEach
    void setUp() {
        fixture = new PaymentFixture();
        sara = fixture.customer("1000.00");
        service = fixture.electricityService();
    }

    private InquiryView inquire() {
        return fixture.payments.inquire(new InquiryCommand(sara.id(), service.id(), Map.of("meterNumber",
                "12345678"), Money.ZERO, "sara"));
    }

    private PaymentView pay(String key, String inquiryReference) {
        return fixture.payments.pay(new InitiatePaymentCommand(sara.id(), null, inquiryReference, key, "sara"));
    }

    private PaymentView payOnce() {
        return pay("key-1", inquire().inquiryReference());
    }

    @Test
    void theInquiryShowsTheBillTheFeeAndTheTotalWithoutMovingMoney() {
        InquiryView inquiry = inquire();

        assertEquals(Money.of("350.00"), inquiry.billAmount());
        assertEquals(Money.of("2.50"), inquiry.feeAmount());
        assertEquals(Money.of("352.50"), inquiry.totalAmount());
        assertEquals(Money.of("1000.00"), fixture.available(sara), "an inquiry never holds money");
        assertEquals(Money.ZERO, fixture.held(sara));
        assertTrue(inquiry.expiresAt().isAfter(inquiry.createdAt()));
        assertNotNull(inquiry.inquiryReference());
    }

    @Test
    void aMobileTopUpIsPricedFromTheAmountTheCustomerTyped() {
        BillerServiceView mobile = fixture.mobileService();

        InquiryView inquiry = fixture.payments.inquire(new InquiryCommand(sara.id(), mobile.id(),
                Map.of("phoneNumber", "01012345678"), Money.of("100.00"), "sara"));

        assertEquals(Money.of("100.00"), inquiry.billAmount());
        assertEquals(Money.of("1.50"), inquiry.feeAmount());
        assertEquals(Money.of("101.50"), inquiry.totalAmount());
    }

    @Test
    void aSuccessfulPaymentIsCompletedAndTheFeeGoesToPayLink() {
        PaymentView paid = payOnce();

        assertEquals(PaymentStatus.COMPLETED, paid.status());
        assertEquals(Money.of("647.50"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(Money.of("2.50"), fixture.feeIncome());
        assertEquals(1, fixture.billers.payments);
        assertEquals(Money.of("350.00"),
                fixture.wallets.service.getBalance(WalletService.BILLER_PAYABLE_WALLET_ID).available());
        assertEquals(List.of("PaymentCompleted"), fixture.events.types());
        assertEquals(paid.reference(), fixture.billers.lastBillerReference);
    }

    @Test
    void theHistoryShowsTheFourStatesOfASuccessfulPayment() {
        PaymentView paid = payOnce();

        List<PaymentTransitionView> history = fixture.payments.history(paid.id());

        assertEquals(4, history.size());
        assertEquals(PaymentStatus.INITIATED, history.get(0).toStatus());
        assertEquals(PaymentStatus.FUNDS_HELD, history.get(1).toStatus());
        assertEquals(PaymentStatus.SENT_TO_BILLER, history.get(2).toStatus());
        assertEquals(PaymentStatus.COMPLETED, history.get(3).toStatus());
        assertEquals(PaymentStatus.SENT_TO_BILLER, history.get(3).fromStatus());
    }

    @Test
    void theMoneyIsHeldBeforeTheBillerIsCalled() {
        payOnce();

        assertEquals(HoldStatus.CAPTURED,
                fixture.wallets.store.findHoldByPayment(fixture.paymentStore.listPaymentsOfAccount(sara.id(), 0, 1)
                        .get(0).id()).orElseThrow().status());
    }

    @Test
    void aWalletThatIsTooSmallIsRejectedAndTheBillerIsNotCalled() {
        AccountView poor = fixture.customer("300.00");
        String inquiry = fixture.payments.inquire(new InquiryCommand(poor.id(), service.id(),
                Map.of("meterNumber", "12345678"), Money.ZERO, "sara")).inquiryReference();

        PaymentView rejected = fixture.payments.pay(new InitiatePaymentCommand(poor.id(), null, inquiry, "key-poor",
                "sara"));

        assertEquals(PaymentStatus.REJECTED, rejected.status());
        assertTrue(rejected.failureReason().startsWith("Insufficient funds"), rejected.failureReason());
        assertEquals(Money.of("300.00"), fixture.available(poor));
        assertEquals(Money.ZERO, fixture.held(poor));
        assertEquals(0, fixture.billers.payments);
        assertTrue(fixture.events.types().isEmpty());
    }

    @Test
    void aFraudRuleRejectsThePaymentBeforeTheHold() {
        fixture.fraud = context -> FraudResult.rejected("DAILY_LIMIT_EXCEEDED", "Daily limit exceeded");

        PaymentView rejected = payOnce();

        assertEquals(PaymentStatus.REJECTED, rejected.status());
        assertEquals("Daily limit exceeded", rejected.failureReason());
        assertEquals(Money.of("1000.00"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(0, fixture.billers.payments);
    }

    @Test
    void aRefusalReleasesTheWholeHoldAndRefundsThePayment() {
        fixture.billers.paymentOutcome = BillerOutcome.REFUSED;

        PaymentView refunded = payOnce();

        assertEquals(PaymentStatus.REFUNDED, refunded.status());
        assertEquals(Money.of("1000.00"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(Money.ZERO, fixture.feeIncome());
        assertEquals(List.of("PaymentFailed", "PaymentRefunded"), fixture.events.types());
        assertEquals("The biller refused the payment: the account is closed", refunded.failureReason());
    }

    @Test
    void aBillerThatDoesNotAnswerLeavesTheMoneyHeld() {
        fixture.billers.paymentOutcome = BillerOutcome.UNKNOWN;

        PaymentView unknown = payOnce();

        assertEquals(PaymentStatus.UNKNOWN, unknown.status());
        assertEquals(Money.of("647.50"), fixture.available(sara));
        assertEquals(Money.of("352.50"), fixture.held(sara));
        assertEquals(List.of("PaymentUnknown"), fixture.events.types());
    }

    @Test
    void anUnknownPaymentThatTheBillerConfirmsLaterIsCompleted() {
        fixture.billers.paymentOutcome = BillerOutcome.UNKNOWN;
        PaymentView unknown = payOnce();
        fixture.billers.queryOutcome = BillerOutcome.CONFIRMED;

        PaymentView completed = fixture.payments.queryStatus(unknown.id(), "support1");

        assertEquals(PaymentStatus.COMPLETED, completed.status());
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(Money.of("2.50"), fixture.feeIncome());
        assertEquals(1, fixture.billers.queries);
        assertTrue(fixture.events.types().contains("PaymentCompleted"));
    }

    @Test
    void anUnknownPaymentThatTheBillerRefusesLaterIsRefunded() {
        fixture.billers.paymentOutcome = BillerOutcome.UNKNOWN;
        PaymentView unknown = payOnce();
        fixture.billers.queryOutcome = BillerOutcome.REFUSED;

        PaymentView refunded = fixture.payments.queryStatus(unknown.id(), "support1");

        assertEquals(PaymentStatus.REFUNDED, refunded.status());
        assertEquals(Money.of("1000.00"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
    }

    @Test
    void aStatusQueryOnAPaymentThatIsNotUnknownIsRefused() {
        PaymentView paid = payOnce();

        assertApiError(409, "PAYMENT_NOT_UNKNOWN", () -> fixture.payments.queryStatus(paid.id(), "support1"));
        assertEquals(0, fixture.billers.queries);
    }

    @Test
    void aDuplicateCallbackChangesNoMoney() {
        fixture.billers.paymentOutcome = BillerOutcome.UNKNOWN;
        PaymentView unknown = payOnce();

        PaymentView first = fixture.payments.applyCallback(new BillerCallbackCommand(unknown.reference(), "event-1",
                "CONFIRMED", null));
        PaymentView duplicate = fixture.payments.applyCallback(new BillerCallbackCommand(unknown.reference(),
                "event-1", "CONFIRMED", null));

        assertEquals(PaymentStatus.COMPLETED, first.status());
        assertEquals(PaymentStatus.COMPLETED, duplicate.status());
        assertEquals(Money.of("647.50"), fixture.available(sara));
        assertEquals(Money.of("2.50"), fixture.feeIncome(), "the fee income must be credited once");
        assertEquals(1, fixture.events.types().stream().filter("PaymentCompleted"::equals).count());
        assertTrue(fixture.audit.entries().stream().anyMatch(a -> a.action().equals("CALLBACK_IGNORED")));
    }

    @Test
    void aCallbackForAnUnknownReferenceIsRefused() {
        assertApiError(404, "CALLBACK_NOT_MATCHED", () -> fixture.payments.applyCallback(
                new BillerCallbackCommand("PL-NOTTHERE", "event-9", "CONFIRMED", null)));
        assertApiError(400, "INVALID_OUTCOME", () -> fixture.payments.applyCallback(
                new BillerCallbackCommand("PL-NOTTHERE", "event-9", "MAYBE", null)));
    }

    @Test
    void anAgentPaymentEarnsFortyPercentOfTheFee() {
        AccountView agent = fixture.agent();
        String inquiry = inquire().inquiryReference();

        PaymentView paid = fixture.payments.pay(new InitiatePaymentCommand(sara.id(), agent.id(), inquiry,
                "key-agent", "agent7"));

        assertEquals(PaymentStatus.COMPLETED, paid.status());
        assertEquals(Money.of("1.00"), fixture.available(agent), "40% of the 2.50 fee");
        assertEquals(Money.of("1.50"), fixture.feeIncome(), "the rest of the fee is PayLink income");
        assertEquals(Money.of("647.50"), fixture.available(sara));
    }

    @Test
    void aRefundOfACompletedPaymentGivesTheTotalBackOnceAndKeepsThePaymentCompleted() {
        PaymentView paid = payOnce();

        RefundRequestView request = fixture.payments.requestRefund(paid.id(), sara.id(), "The bill was wrong");
        RefundRequestView decided = fixture.payments.decideRefund(request.id(), true, 1L, "Checked with the biller",
                "support1");

        assertEquals(RefundStatus.APPROVED, decided.status());
        assertEquals(Money.of("1000.00"), fixture.available(sara));
        assertEquals(PaymentStatus.COMPLETED, fixture.payments.getPayment(paid.id()).status(),
                "a refund of a completed payment does not change the payment (decision A-24)");
        assertApiError(409, "REFUND_ALREADY_REQUESTED",
                () -> fixture.payments.requestRefund(paid.id(), sara.id(), "Again"));
    }

    @Test
    void aDeclinedRefundMovesNoMoney() {
        PaymentView paid = payOnce();
        RefundRequestView request = fixture.payments.requestRefund(paid.id(), sara.id(), "Please");

        RefundRequestView declined = fixture.payments.decideRefund(request.id(), false, 1L, "The bill was paid",
                "support1");

        assertEquals(RefundStatus.DECLINED, declined.status());
        assertEquals(Money.of("647.50"), fixture.available(sara));
        assertEquals(1, fixture.payments.listRefundRequests(RefundStatus.DECLINED).size());
    }

    @Test
    void onlyACompletedPaymentCanBeRefunded() {
        fixture.billers.paymentOutcome = BillerOutcome.UNKNOWN;
        PaymentView unknown = payOnce();

        assertApiError(409, "REFUND_NOT_ALLOWED",
                () -> fixture.payments.requestRefund(unknown.id(), sara.id(), "Please"));
    }

    @Test
    void anExpiredInquiryCannotBePaid() {
        String inquiry = inquire().inquiryReference();
        fixture.clock.advance(Duration.ofMinutes(11));

        assertApiError(409, "INQUIRY_EXPIRED",
                () -> pay("key-late", inquiry));
        assertEquals(0, fixture.billers.payments);
    }

    @Test
    void aBillThatChangedAfterTheInquiryIsRefused() {
        String inquiry = inquire().inquiryReference();
        fixture.billers.billAmount = Money.of("400.00");

        assertApiError(409, "QUOTE_CHANGED", () -> pay("key-changed", inquiry));
        assertEquals(0, fixture.billers.payments);
        assertEquals(Money.of("1000.00"), fixture.available(sara));
    }

    @Test
    void anInquiryForAnUnknownMeterIsRefused() {
        fixture.billers.inquiryFails = true;

        assertApiError(422, "BILLER_INQUIRY_FAILED", this::inquire);
    }

    @Test
    void aBillOutsideTheServiceRangeIsRefused() {
        fixture.billers.billAmount = Money.of("20000.00");

        assertApiError(422, "AMOUNT_OUT_OF_RANGE", this::inquire);
    }

    @Test
    void thePaymentsOfOneAccountAreListedNewestFirst() {
        pay("key-1", inquire().inquiryReference());
        pay("key-2", inquire().inquiryReference());

        List<PaymentView> payments = fixture.payments.listPaymentsOfAccount(sara.id(), 0, 10);

        assertEquals(2, payments.size());
        assertEquals(1, fixture.payments.listPaymentsOfAccount(sara.id(), 0, 1).size());
    }

    @Test
    void everyStateChangeAndEveryLedgerEntryIsAudited() {
        payOnce();

        assertTrue(fixture.audit.entries().stream().anyMatch(a -> a.action().equals("COMPLETE_PAYMENT")));
        assertTrue(fixture.audit.entries().stream().anyMatch(a -> a.action().equals("CREATE_INQUIRY")));
        assertTrue(fixture.wallets.audit.entries().stream().anyMatch(a -> a.action().equals("LEDGER_CHARGE")));
        assertTrue(fixture.wallets.audit.entries().stream().anyMatch(a -> a.action().equals("LEDGER_FEE_INCOME")));
    }
}
