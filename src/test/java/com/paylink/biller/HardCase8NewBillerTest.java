package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.billercatalog.api.BillerCatalogService;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.BillerView;
import com.paylink.billercatalog.api.CreateBillerCommand;
import com.paylink.billercatalog.api.CreateServiceCommand;
import com.paylink.billercatalog.api.ProtocolType;
import com.paylink.billercatalog.api.ServiceFieldInput;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.biller.api.BillerAdapter;
import com.paylink.biller.api.BillerRequest;
import com.paylink.biller.api.InquiryResult;
import com.paylink.biller.api.PaymentResult;
import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.RealBillerGateway;
import com.paylink.common.Money;
import com.paylink.payment.api.InitiatePaymentCommand;
import com.paylink.payment.api.InquiryCommand;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentTransitionView;
import com.paylink.payment.api.PaymentView;
import com.paylink.payment.application.PaymentEventPublisher;
import com.paylink.payment.application.PaymentServiceImpl;
import com.paylink.support.PaymentFixture;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Hard case 8: a new biller must be added by adding only its integration (an adapter)
 * and configuration (biller, service and required fields); existing modules do not change.
 */
class HardCase8NewBillerTest {

    /** The new integration for the test biller. No existing module is changed. */
    private static final class NetCoTestAdapter implements BillerAdapter {
        private static final String BILL_ID = "NC-BILL-1";
        private static final Money BILL_AMOUNT = Money.of("250.00");

        @Override
        public InquiryResult inquiry(Map<String, String> customerInput) {
            if (!"CUST01".equals(customerInput.get("customerCode"))) {
                throw new IllegalStateException("Expected customerCode=CUST01, got " + customerInput);
            }
            return InquiryResult.of(BILL_ID, BILL_AMOUNT);
        }

        @Override
        public PaymentResult pay(BillerRequest request) {
            if (!BILL_ID.equals(request.billId())) {
                throw new IllegalStateException("Expected billId=" + BILL_ID + ", got " + request.billId());
            }
            return PaymentResult.confirmed("NC-REF-" + request.paymentReference());
        }

        @Override
        public PaymentResult queryStatus(String billerReference) {
            return PaymentResult.unknown(billerReference);
        }
    }

    @Test
    void aNewBillerOnlyNeedsAnAdapterAndCatalogConfiguration() {
        PaymentFixture fixture = new PaymentFixture();
        AccountView sara = fixture.customer("1000.00");

        // 1. Configuration: add the new biller and service through the existing catalog module.
        BillerCatalogService catalog = fixture.catalog;
        BillerView netCo = catalog.createBiller(
                new CreateBillerCommand("NETCO", "NetCo", ProtocolType.CSV_BATCH), "admin1");
        BillerServiceView internet = catalog.addService(netCo.id(),
                new CreateServiceCommand("Internet", ServiceType.INTERNET,
                        Money.of("5.00"), Money.of("10000.00"),
                        List.of(new ServiceFieldInput("customerCode", "Customer code",
                                "^[A-Z0-9]{4,10}$", true))),
                "admin1");
        assertEquals("NETCO", netCo.code());
        assertEquals(ServiceType.INTERNET, internet.serviceType());

        // 2. Integration: add one adapter implementation and register it in the factory.
        BillerAdapterFactory factory = new BillerAdapterFactory(Map.of(
                "NETCO", new NetCoTestAdapter()
        ));
        RealBillerGateway gateway = new RealBillerGateway(factory,
                "http://localhost:8080/api/billers/topupnet/callback");

        // 3. Existing Payment Processing is used unchanged, wired to the new gateway.
        PaymentServiceImpl payments = new PaymentServiceImpl(
                fixture.paymentStore, fixture.catalog, fixture.fees, fixture.wallets.service,
                fixture.accounts, fixture.fraud, gateway,
                new PaymentEventPublisher(fixture.events, fixture.clock),
                fixture.audit, fixture.config, fixture.clock);

        // Inquiry uses the new adapter and the default INTERNET fee from configuration.
        InquiryView inquiry = payments.inquire(new InquiryCommand(
                sara.id(), internet.id(), Map.of("customerCode", "CUST01"), Money.ZERO, "sara"));
        assertEquals(Money.of("250.00"), inquiry.billAmount());
        assertEquals(Money.of("4.00"), inquiry.feeAmount());
        assertEquals(Money.of("254.00"), inquiry.totalAmount());
        assertNotNull(inquiry.inquiryReference());

        // Payment completes through the existing wallet, fee, fraud and state modules.
        PaymentView payment = payments.pay(new InitiatePaymentCommand(
                sara.id(), null, inquiry.inquiryReference(), "hc8-key-1", "sara"));
        assertEquals(PaymentStatus.COMPLETED, payment.status());
        assertEquals("NC-REF-" + payment.reference(), payment.billerReference());
        assertEquals(Money.of("250.00"), payment.billAmount());
        assertEquals(Money.of("4.00"), payment.feeAmount());
        assertEquals(Money.of("254.00"), payment.totalAmount());

        assertEquals(Money.of("746.00"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(Money.of("4.00"), fixture.feeIncome());
        assertTrue(fixture.events.types().contains("PaymentCompleted"));

        List<PaymentTransitionView> history = payments.history(payment.id());
        assertEquals(List.of("INITIATED", "FUNDS_HELD", "SENT_TO_BILLER", "COMPLETED"),
                history.stream().map(t -> t.toStatus().name()).toList());

        // Audit shows the catalog configuration and the payment completed without module changes.
        assertTrue(fixture.audit.entries().stream().anyMatch(e -> "CREATE_BILLER".equals(e.action())));
        assertTrue(fixture.audit.entries().stream().anyMatch(e -> "CREATE_BILLER_SERVICE".equals(e.action())));
        assertTrue(fixture.audit.entries().stream().anyMatch(e -> "COMPLETE_PAYMENT".equals(e.action())));
    }
}