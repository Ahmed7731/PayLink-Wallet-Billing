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
import com.paylink.biller.application.AquaCoAdapter;
import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.BillerSettings;
import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.application.PaymentUnknownListener;
import com.paylink.biller.application.RealBillerGateway;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
import com.paylink.biller.mock.AquaCoMockController;
import com.paylink.biller.mock.ElectroCoMockController;
import com.paylink.biller.mock.TopUpNetMockController;
import com.paylink.common.Money;
import com.paylink.common.config.ConfigProvider;
import com.paylink.common.events.PaymentUnknown;
import com.paylink.payment.api.InitiatePaymentCommand;
import com.paylink.payment.api.InquiryCommand;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentTransitionView;
import com.paylink.payment.api.PaymentView;
import com.paylink.payment.application.PaymentEventPublisher;
import com.paylink.payment.application.PaymentServiceImpl;
import com.paylink.support.PaymentFixture;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** Hard case 2: ElectroCo takes 12 seconds to answer -> 10s timeout -> UNKNOWN, hold kept, 1/5/15 retries. */
class HardCase2TimeoutIntegrationTest {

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
    void electroCo12SecondDelayBecomesUnknownAndRetriesAt1_5_15Minutes() {
        InquiryView inquiry = payments.inquire(new InquiryCommand(
                sara.id(), electroService.id(), Map.of("meterNumber", "M-1001"), Money.ZERO, "sara"));
        assertEquals(Money.of("350.00"), inquiry.billAmount());
        assertEquals(Money.of("2.50"), inquiry.feeAmount());
        assertEquals(Money.of("352.50"), inquiry.totalAmount());

        server.electro().setFault(Map.of(
                "mode", "delay", "delayMs", 12000, "count", 1, "target", "pay"));

        long start = System.currentTimeMillis();
        PaymentView payment = payments.pay(new InitiatePaymentCommand(
                sara.id(), null, inquiry.inquiryReference(), "hc2-key-1", "sara"));
        long elapsed = System.currentTimeMillis() - start;

        assertTrue(elapsed >= 9000 && elapsed <= 15000,
                "Expected ~10s timeout, took " + elapsed + " ms");
        assertEquals(PaymentStatus.UNKNOWN, payment.status());
        assertEquals(Money.of("647.50"), fixture.available(sara));
        assertEquals(Money.of("352.50"), fixture.held(sara));
        assertTrue(fixture.events.types().contains("PaymentUnknown"));

        List<PaymentTransitionView> history = payments.history(payment.id());
        assertEquals(List.of("INITIATED", "FUNDS_HELD", "SENT_TO_BILLER", "UNKNOWN"),
                history.stream().map(t -> t.toStatus().name()).toList());

        ConfigProvider retryConfig = new ConfigProvider() {
            @Override
            public String get(String key) {
                if ("unknown.retry_minutes".equals(key)) {
                    return "1,5,15";
                }
                if ("biller.timeout_seconds".equals(key)) {
                    return "10";
                }
                return fixture.config.get(key);
            }
        };
        BillerSettings settings = new BillerSettings(retryConfig);
        ManualRetryScheduler scheduler = new ManualRetryScheduler();
        PaymentUnknownListener listener = new PaymentUnknownListener(payments, settings, scheduler, null);

        Instant before = Instant.now();
        listener.onPaymentUnknown(new PaymentUnknown(
                payment.id(), payment.reference(), payment.accountId(), before));

        assertEquals(3, scheduler.scheduled().size());
        Instant t1 = scheduler.scheduled().get(0).runAt();
        Instant t5 = scheduler.scheduled().get(1).runAt();
        Instant t15 = scheduler.scheduled().get(2).runAt();

        assertTrue(Duration.between(before, t1).toSeconds() >= 55
                && Duration.between(before, t1).toSeconds() <= 70);
        assertTrue(Duration.between(before, t5).toSeconds() >= 290
                && Duration.between(before, t5).toSeconds() <= 310);
        assertTrue(Duration.between(before, t15).toSeconds() >= 890
                && Duration.between(before, t15).toSeconds() <= 910);

        scheduler.scheduled().get(0).command().execute();

        PaymentView completed = payments.getPayment(payment.id());
        assertEquals(PaymentStatus.COMPLETED, completed.status());
        assertEquals(Money.of("647.50"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(Money.of("2.50"), fixture.feeIncome());

        scheduler.scheduled().get(1).command().execute();
        scheduler.scheduled().get(2).command().execute();
        assertEquals(PaymentStatus.COMPLETED, payments.getPayment(payment.id()).status());
        assertEquals(Money.of("2.50"), fixture.feeIncome());
    }
}