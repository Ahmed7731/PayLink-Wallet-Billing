package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.WalletService;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.biller.application.AquaCoAdapter;
import com.paylink.biller.application.BillerAdapterFactory;
import com.paylink.biller.application.ElectroCoAdapter;
import com.paylink.biller.application.RealBillerGateway;
import com.paylink.biller.application.TopUpNetAdapter;
import com.paylink.biller.infrastructure.http.HttpClients;
import com.paylink.biller.mock.AquaCoMockController;
import com.paylink.biller.mock.ElectroCoMockController;
import com.paylink.biller.mock.TopUpNetMockController;
import com.paylink.biller.web.BillerCallbackController;
import com.paylink.common.Money;
import com.paylink.payment.api.InitiatePaymentCommand;
import com.paylink.payment.api.InquiryCommand;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentStatus;
import com.paylink.payment.api.PaymentView;
import com.paylink.payment.application.PaymentEventPublisher;
import com.paylink.payment.application.PaymentServiceImpl;
import com.paylink.support.PaymentFixture;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

/**
 * Hard case 6: TopUpNet calls the callback twice with "success".
 * Payment completes once; the second callback is ignored and logged.
 */
class HardCase6DuplicateCallbackIntegrationTest {

    private static final class CallbackJdbc extends JdbcTemplate {
        private final Set<String> eventIds = new HashSet<>();
        private final List<String> insertedStatuses = new ArrayList<>();
        private String paymentStatus = "UNKNOWN";

        @Override
        @SuppressWarnings("unchecked")
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            if (sql.contains("COUNT(*)")) {
                String eventId = String.valueOf(args[0]);
                return (T) Integer.valueOf(eventIds.contains(eventId) ? 1 : 0);
            }
            throw new UnsupportedOperationException(sql);
        }

        @Override
        public <T> List<T> queryForList(String sql, Class<T> elementType, Object... args) {
            if (sql.contains("SELECT status FROM payment")) {
                return List.of(elementType.cast(paymentStatus));
            }
            return List.of();
        }

        @Override
        public int update(String sql, Object... args) {
            if (sql.contains("INSERT INTO biller_callback_event")) {
                String eventId = String.valueOf(args[1]);
                String status = String.valueOf(args[4]);
                eventIds.add(eventId);
                insertedStatuses.add(status);
                return 1;
            }
            return 0;
        }
    }

    private MockBillerServer server;
    private PaymentFixture fixture;
    private PaymentServiceImpl payments;
    private AccountView sara;
    private BillerServiceView mobileService;
    private CallbackJdbc jdbc;
    private BillerCallbackController callbackController;

    private final RestClient http = HttpClients.create(10);

    @BeforeEach
    void setUp() {
        ElectroCoMockController electro = new ElectroCoMockController();
        AquaCoMockController aqua = new AquaCoMockController(0, 0);
        TopUpNetMockController topup = new TopUpNetMockController();
        server = new MockBillerServer(electro, aqua, topup);

        fixture = new PaymentFixture();
        sara = fixture.customer("1000.00");
        mobileService = fixture.mobileService();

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

        TopUpNetAdapter topupAdapter = new TopUpNetAdapter(server.baseUrl(), "dev-secret", http);
        jdbc = new CallbackJdbc();
        callbackController = new BillerCallbackController(topupAdapter, payments, jdbc, fixture.audit);

        server.topup().setFault(Map.of(
                "mode", "normal", "callback", "none", "callbackDelayMs", 0, "count", 1));
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void duplicateTopUpNetCallbackIsIgnoredAndLogged() {
        InquiryView inquiry = payments.inquire(new InquiryCommand(
                sara.id(), mobileService.id(),
                Map.of("phoneNumber", "01000000001"), Money.of("100.00"), "sara"));
        assertEquals(Money.of("100.00"), inquiry.billAmount());
        assertEquals(Money.of("1.50"), inquiry.feeAmount());
        assertEquals(Money.of("101.50"), inquiry.totalAmount());

        PaymentView unknown = payments.pay(new InitiatePaymentCommand(
                sara.id(), null, inquiry.inquiryReference(), "hc6-key-1", "sara"));
        assertEquals(PaymentStatus.UNKNOWN, unknown.status());
        assertTrue(unknown.billerReference().startsWith("TU-"));
        assertEquals(Money.of("898.50"), fixture.available(sara));
        assertEquals(Money.of("101.50"), fixture.held(sara));

        String eventId = "EVT-HC6-1";
        Map<String, Object> body = Map.of(
                "eventId", eventId,
                "topupReference", unknown.billerReference(),
                "paymentReference", unknown.reference(),
                "status", "success");

        Map<String, Object> first = callbackController.callback("dev-secret", body);
        assertEquals(Boolean.TRUE, first.get("ok"));
        assertEquals("APPLIED", first.get("status"));

        PaymentView completed = payments.getPayment(unknown.id());
        assertEquals(PaymentStatus.COMPLETED, completed.status());
        assertEquals(Money.of("898.50"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(Money.of("1.50"), fixture.feeIncome());
        assertEquals(3, ledgerCountForPayment(sara.walletId(), unknown.id()),
                "Customer wallet: HOLDx2 + CHARGE = 3 entries");
        assertEquals(1, ledgerCountForPayment(WalletService.FEE_INCOME_WALLET_ID, unknown.id()),
                "Fee income wallet: FEE_INCOME = 1 entry");

        Map<String, Object> second = callbackController.callback("dev-secret", body);
        assertEquals(Boolean.TRUE, second.get("ok"));
        assertEquals("IGNORED_DUPLICATE", second.get("status"));

        assertEquals(PaymentStatus.COMPLETED, payments.getPayment(unknown.id()).status());
        assertEquals(Money.of("898.50"), fixture.available(sara));
        assertEquals(Money.ZERO, fixture.held(sara));
        assertEquals(Money.of("1.50"), fixture.feeIncome());
        assertEquals(3, ledgerCountForPayment(sara.walletId(), unknown.id()),
                "Duplicate callback must not add customer ledger entries");
        assertEquals(1, ledgerCountForPayment(WalletService.FEE_INCOME_WALLET_ID, unknown.id()),
                "Duplicate callback must not add fee entries");
        assertEquals(1, jdbc.insertedStatuses.size(),
                "Duplicate callback must not insert a second biller_callback_event row");
        assertEquals("APPLIED", jdbc.insertedStatuses.get(0));

        boolean loggedDuplicate = fixture.audit.entries().stream().anyMatch(e ->
                "CALLBACK_IGNORED_DUPLICATE".equals(e.action())
                        && "biller_callback_event".equals(e.entityType())
                        && eventId.equals(e.entityId()));
        assertTrue(loggedDuplicate, "Duplicate callback must be logged in audit_log");
    }

    private int ledgerCountForPayment(UUID walletId, UUID paymentId) {
        return (int) fixture.wallets.service.getHistory(walletId, 0, 100).stream()
                .filter(e -> paymentId.equals(e.paymentId()))
                .count();
    }
}