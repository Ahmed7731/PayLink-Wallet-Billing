package com.paylink.payment;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.BillerView;
import com.paylink.billercatalog.api.ProtocolType;
import com.paylink.billercatalog.web.AdminBillerController;
import com.paylink.billercatalog.web.BillerCatalogController;
import com.paylink.common.Money;
import com.paylink.fees.web.FeeQuoteController;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import com.paylink.payment.api.RefundRequestView;
import com.paylink.payment.api.RefundStatus;
import com.paylink.payment.web.InquiryController;
import com.paylink.payment.web.PaymentController;
import com.paylink.payment.web.RefundController;
import com.paylink.support.PaymentFixture;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Calls the controllers directly (no web server), to check how a request becomes a service call, and that the
 * admin endpoints refuse a customer (FR-6 scenario 4).
 */
class PaymentControllersTest {

    private PaymentFixture fixture;
    private AccountView sara;
    private BillerServiceView service;
    private InquiryController inquiries;
    private PaymentController payments;
    private RefundController refunds;

    @BeforeEach
    void setUp() {
        fixture = new PaymentFixture();
        sara = fixture.customer("1000.00");
        service = fixture.electricityService();
        inquiries = new InquiryController(fixture.payments);
        payments = new PaymentController(fixture.payments);
        refunds = new RefundController(fixture.payments);
    }

    @Test
    void anInquiryThroughTheControllerUsesTheAmountFromTheBody() {
        var inquiry = inquiries.inquire(new InquiryController.InquiryRequest(sara.id(), service.id(),
                Map.of("meterNumber", "12345678"), null), "sara");

        assertEquals("352.50", inquiry.totalAmount().amount().toPlainString());
        assertEquals(inquiry.inquiryReference(),
                inquiries.inquiry(inquiry.inquiryReference()).inquiryReference());
    }

    @Test
    void aPaymentThroughTheControllerNeedsTheIdempotencyKeyHeader() {
        String reference = inquiries.inquire(new InquiryController.InquiryRequest(sara.id(), service.id(),
                Map.of("meterNumber", "12345678"), null), "sara").inquiryReference();

        PaymentView paid = payments.pay(new PaymentController.PayRequest(sara.id(), null, reference), "key-1", "sara");

        assertEquals(PaymentStatus.COMPLETED, paid.status());
        assertEquals(paid.id(), payments.payment(paid.id()).id());
        assertEquals(1, payments.payments(null, sara.id(), 0, 20).size());
        assertEquals(1, payments.payments(paid.reference(), null, 0, 20).size());
        assertEquals(4, payments.transitions(paid.id()).size());
        assertApiError(400, "IDEMPOTENCY_KEY_REQUIRED", () -> payments.pay(
                new PaymentController.PayRequest(sara.id(), null, reference), " ", "sara"));
    }

    @Test
    void aRefundRequestGoesThroughTheControllers() {
        String reference = inquiries.inquire(new InquiryController.InquiryRequest(sara.id(), service.id(),
                Map.of("meterNumber", "12345678"), null), "sara").inquiryReference();
        PaymentView paid = payments.pay(new PaymentController.PayRequest(sara.id(), null, reference), "key-1",
                "sara");

        RefundRequestView requested = payments.requestRefund(paid.id(), new PaymentController.RefundRequestBody(
                sara.id(), "The bill was wrong"));
        RefundRequestView approved = refunds.approve(requested.id(),
                new RefundController.DecisionRequest(1L, "Checked"), "support1");

        assertEquals(RefundStatus.APPROVED, approved.status());
        assertEquals(1, refunds.requests(null).size());
        assertTrue(refunds.requests(RefundStatus.PENDING).isEmpty());
        assertEquals("1000.00", fixture.available(sara).amount().toPlainString());
    }

    @Test
    void aStatusQueryThroughTheControllerIsRefusedForACompletedPayment() {
        String reference = inquiries.inquire(new InquiryController.InquiryRequest(sara.id(), service.id(),
                Map.of("meterNumber", "12345678"), null), "sara").inquiryReference();
        PaymentView paid = payments.pay(new PaymentController.PayRequest(sara.id(), null, reference), "key-1",
                "sara");

        assertApiError(409, "PAYMENT_NOT_UNKNOWN", () -> payments.queryStatus(paid.id(), "support1"));
    }

    @Test
    void aLateCallbackThroughTheControllerCompletesAnUnknownPayment() {
        fixture.billers.paymentOutcome = com.paylink.payment.application.BillerOutcome.UNKNOWN;
        String reference = inquiries.inquire(new InquiryController.InquiryRequest(sara.id(), service.id(),
                Map.of("meterNumber", "12345678"), null), "sara").inquiryReference();
        PaymentView unknown = payments.pay(new PaymentController.PayRequest(sara.id(), null, reference), "key-1",
                "sara");
        assertEquals(PaymentStatus.UNKNOWN, unknown.status());

        PaymentView completed = payments.callback(new PaymentController.CallbackRequest(unknown.reference(),
                "event-1", "CONFIRMED", null));

        assertEquals(PaymentStatus.COMPLETED, completed.status());
        assertEquals("647.50", fixture.available(sara).amount().toPlainString());
    }

    @Test
    void onlyAnAdminMayChangeTheCatalog() {
        AdminBillerController admin = new AdminBillerController(fixture.catalog);
        AdminBillerController.BillerRequest body = new AdminBillerController.BillerRequest("AQUACO", "AquaCo",
                ProtocolType.SOAP_XML);

        assertApiError(403, "FORBIDDEN", () -> admin.createBiller(body, "sara", "CUSTOMER"));
        assertApiError(403, "FORBIDDEN", () -> admin.createBiller(body, "sara", null));

        BillerView created = admin.createBiller(body, "admin1", "ADMIN");
        assertEquals("AQUACO", created.code());
        assertEquals(2, admin.billers().size());
    }

    @Test
    void aCustomerSeesOnlyTheActiveBillersAndTheFieldsOfAService() {
        BillerCatalogController catalog = new BillerCatalogController(fixture.catalog);
        AdminBillerController admin = new AdminBillerController(fixture.catalog);
        BillerView other = admin.createBiller(new AdminBillerController.BillerRequest("AQUACO", "AquaCo",
                ProtocolType.SOAP_XML), "admin1", "ADMIN");
        admin.disableBiller(other.id(), new AdminBillerController.ActiveRequest(false, "Contract ended"), "admin1",
                "ADMIN");

        List<BillerView> billers = catalog.billers();

        assertEquals(1, billers.size());
        assertEquals("ELECTROCO", billers.get(0).code());
        assertEquals("meterNumber", catalog.service(service.id()).fields().get(0).fieldName());
    }

    @Test
    void aFeeQuoteThroughTheControllerNeedsTheService() {
        FeeQuoteController fees = new FeeQuoteController(fixture.fees, fixture.catalog);

        var quote = fees.quote(new FeeQuoteController.QuoteRequest(service.billerId(), service.id(),
                new BigDecimal("350.00")));

        assertEquals("2.50", quote.feeAmount().amount().toPlainString());
        assertEquals("352.50", quote.totalAmount().amount().toPlainString());
        assertApiError(400, "INVALID_AMOUNT", () -> fees.quote(new FeeQuoteController.QuoteRequest(
                service.billerId(), service.id(), new BigDecimal("10.005"))));
    }

    @Test
    void theInquiryControllerRefusesMoreThanTwoDecimals() {
        BillerServiceView mobile = fixture.mobileService();

        assertApiError(400, "INVALID_AMOUNT", () -> inquiries.inquire(new InquiryController.InquiryRequest(
                sara.id(), mobile.id(), Map.of("phoneNumber", "01012345678"), new BigDecimal("10.005")), "sara"));
    }

    @Test
    void aPaymentViewCarriesTheMoneyAndTheState() {
        String reference = inquiries.inquire(new InquiryController.InquiryRequest(sara.id(), service.id(),
                Map.of("meterNumber", "12345678"), null), "sara").inquiryReference();
        PaymentView paid = payments.pay(new PaymentController.PayRequest(sara.id(), null, reference), "key-1",
                "sara");

        assertEquals(Money.of("350.00"), paid.billAmount());
        assertEquals(Money.of("2.50"), paid.feeAmount());
        assertEquals(Money.of("352.50"), paid.totalAmount());
        assertEquals(service.id(), paid.billerServiceId());
    }
}
