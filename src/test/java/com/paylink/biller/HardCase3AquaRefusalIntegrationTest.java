package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.EntryType;
import com.paylink.accounts.api.LedgerEntryView;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.BillerView;
import com.paylink.billercatalog.api.CreateBillerCommand;
import com.paylink.billercatalog.api.CreateServiceCommand;
import com.paylink.billercatalog.api.ProtocolType;
import com.paylink.billercatalog.api.ServiceFieldInput;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.biller.application.AquaCoAdapter;
import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.application.RealBillerGateway;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
import com.paylink.biller.mock.AquaCoMockController;
import com.paylink.biller.mock.ElectroCoMockController;
import com.paylink.biller.mock.TopUpNetMockController;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** Hard case 3: AquaCo refuses with an error code -> FAILED -> hold released -> REFUNDED. */
class HardCase3AquaRefusalIntegrationTest {

    private MockBillerServer server;
    private PaymentFixture fixture;
    private PaymentServiceImpl payments;
    private AccountView sara;
    private BillerServiceView waterService;

    private final RestClient http = HttpClients.create(10);

    @BeforeEach
    void setUp() {
        ElectroCoMockController electro = new ElectroCoMockController();
        AquaCoMockController aqua = new AquaCoMockController(0, 0);
        TopUpNetMockController topup = new TopUpNetMockController();
        server = new MockBillerServer(electro, aqua, topup);

        fixture = new PaymentFixture();
        sara = fixture.customer("1000.00");

        BillerView biller = fixture.catalog.createBiller(
                new CreateBillerCommand("AQUACO", "AquaCo", ProtocolType.SOAP_XML), "admin1");
        waterService = fixture.catalog.addService(biller.id(),
                new CreateServiceCommand("Water", ServiceType.WATER,
                        Money.of("5.00"), Money.of("10000.00"),
                        List.of(new ServiceFieldInput("accountNumber", "Account number", ".*", true))),
                "admin1");

        BillerAdapterFactory factory = new BillerAdapterFactory(Map.of(
                "ELECTROCO", new ElectroCoAdapter(server.baseUrl(), http),
                "AQUACO", new AquaCoAdapter(server.baseUrl(), http),
                "TOPUPNET", new TopUpNetAdapter(server.baseUrl(), "dev-secret", http)
        ));
        RealBillerGateway gateway = new RealBillerGateway(factory,
                "http://localhost:8080/api/billers/topupnet/callback");

        payments = new PaymentServiceImpl(
                fixture.paymentStore, fixture.catalog, fixture.fees, fixture.wallets.service,
                fixture.accounts, fixture.fraud, gateway,
                new PaymentEventPublisher(fixture.events, fixture.clock),
                fixture.audit, fixture.config, fixture.clock);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void aquaCoRefusalReleasesHoldAndRefunds() {
        InquiryView inquiry = payments.inquire(new InquiryCommand(
                sara.id(), waterService.id(), Map.of("accountNumber", "W-2001"), Money.ZERO, "sara"));
        assertEquals(Money.of("120.00"), inquiry.billAmount());
        assertEquals(Money.of("2.50"), inquiry.feeAmount());
        assertEquals(Money.of("122.50"), inquiry.totalAmount());

        server.aqua().setFault(Map.of(
                "mode", "refuse", "errorCode", "ERR_AMOUNT_EXCEEDS_BILL", "count", 1, "target", "pay"));

        PaymentView payment = payments.pay(new InitiatePaymentCommand(
                sara.id(), null, inquiry.inquiryReference(), "hc3-key-1", "sara"));

        assertEquals(PaymentStatus.REFUNDED, payment.status());
        assertNotNull(payment.failureReason());
        assertTrue(payment.failureReason().toLowerCase().contains("refus")
                || payment.failureReason().contains("ERR_AMOUNT_EXCEEDS_BILL"));

        assertEquals(Money.of("1000.00"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(Money.ZERO, fixture.feeIncome());

        List<String> eventTypes = fixture.events.types();
        assertTrue(eventTypes.contains("PaymentFailed"));
        assertTrue(eventTypes.contains("PaymentRefunded"));

        List<PaymentTransitionView> history = payments.history(payment.id());
        assertEquals(List.of("INITIATED", "FUNDS_HELD", "SENT_TO_BILLER", "FAILED", "REFUNDED"),
                history.stream().map(t -> t.toStatus().name()).toList());

        List<LedgerEntryView> entries = fixture.wallets.service.getHistory(sara.walletId(), 0, 50);
        long holdEntries = entries.stream().filter(e -> e.entryType() == EntryType.HOLD).count();
        long releaseEntries = entries.stream().filter(e -> e.entryType() == EntryType.RELEASE).count();
        long chargeEntries = entries.stream().filter(e -> e.entryType() == EntryType.CHARGE).count();
        assertEquals(2, holdEntries);
        assertEquals(2, releaseEntries);
        assertEquals(0, chargeEntries);
    }
}