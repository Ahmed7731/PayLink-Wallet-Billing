package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.BillerView;
import com.paylink.billercatalog.api.CreateBillerCommand;
import com.paylink.billercatalog.api.CreateServiceCommand;
import com.paylink.billercatalog.api.ProtocolType;
import com.paylink.billercatalog.api.ServiceFieldInput;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.application.RealBillerGateway;
import com.paylink.biller.application.AquaCoAdapter;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
import com.paylink.biller.mock.AquaCoMockController;
import com.paylink.biller.mock.ElectroCoMockController;
import com.paylink.biller.mock.TopUpNetMockController;
import com.paylink.common.Money;
import com.paylink.payment.api.BillerOutcome;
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
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

class ElectroCoV2Test {

    private MockBillerServer server;
    private PaymentFixture fixture;
    private PaymentServiceImpl payments;
    private AccountView sara;
    private BillerServiceView electroService;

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
                new CreateBillerCommand("ELECTROCO", "ElectroCo", ProtocolType.REST_JSON), "admin1");
        electroService = fixture.catalog.addService(biller.id(),
                new CreateServiceCommand("Electricity", ServiceType.ELECTRICITY,
                        Money.of("5.00"), Money.of("10000.00"),
                        List.of(new ServiceFieldInput("meterNumber", "Meter number", ".*", true))),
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
    void electroCoV2UsesNewFieldsPiastersAndSignedRequests() {
        InquiryView inquiry = payments.inquire(new InquiryCommand(
                sara.id(), electroService.id(), Map.of("meterNumber", "M-1001"),
                Money.ZERO, "sara"));
        assertEquals(Money.of("350.00"), inquiry.billAmount());
        assertEquals(Money.of("2.50"), inquiry.feeAmount());
        assertEquals(Money.of("352.50"), inquiry.totalAmount());

        PaymentView payment = payments.pay(new InitiatePaymentCommand(
                sara.id(), null, inquiry.inquiryReference(), "v2-key-1", "sara"));
        assertEquals(PaymentStatus.COMPLETED, payment.status());
        assertTrue(payment.billerReference().startsWith("EC-9001-PAY-"));
        assertEquals(Money.of("647.50"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(Money.of("2.50"), fixture.feeIncome());

        List<PaymentTransitionView> history = payments.history(payment.id());
        assertEquals(List.of("INITIATED", "FUNDS_HELD", "SENT_TO_BILLER", "COMPLETED"),
                history.stream().map(t -> t.toStatus().name()).toList());
    }

    @Test
    void electroCoV2RejectsInvalidSignatureAndOldFields() throws InterruptedException {
        ElectroCoMockController mock = new ElectroCoMockController();

        ResponseEntity<Map<String, Object>> bad = mock.inquiry(
                "{\"meter\":\"M-1001\"}", "invalid-signature");
        assertEquals(401, bad.getStatusCode().value());
        assertEquals("ERR_INVALID_SIGNATURE", bad.getBody().get("errorCode"));

        String oldJson = "{\"meterNumber\":\"M-1001\"}";
        String oldSig = ElectroCoAdapter.sign(
                ElectroCoAdapter.DEFAULT_SIGNING_SECRET, "POST",
                "/mock/electroco/v2/inquiry", oldJson);
        ResponseEntity<Map<String, Object>> oldField = mock.inquiry(oldJson, oldSig);
        assertEquals(200, oldField.getStatusCode().value());
        assertEquals("ERR_METER_REQUIRED", oldField.getBody().get("errorCode"));
    }

    @Test
    void electroCoV2RefusalReturnsRefusedThroughGateway() {
        server.electro().setFault(Map.of(
                "mode", "refuse", "errorCode", "ERR_AMOUNT_EXCEEDS_BILL",
                "count", 1, "target", "pay"));
        InquiryView inquiry = payments.inquire(new InquiryCommand(
                sara.id(), electroService.id(), Map.of("meterNumber", "M-1001"),
                Money.ZERO, "sara"));
        PaymentView payment = payments.pay(new InitiatePaymentCommand(
                sara.id(), null, inquiry.inquiryReference(), "v2-key-refused", "sara"));
        assertEquals(PaymentStatus.REFUNDED, payment.status());
        assertEquals(Money.of("1000.00"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
    }
}