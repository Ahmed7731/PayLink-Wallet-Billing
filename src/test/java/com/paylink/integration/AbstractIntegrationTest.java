package com.paylink.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.TopUpSource;
import com.paylink.accounts.api.WalletBalance;
import com.paylink.accounts.web.AccountController;
import com.paylink.accounts.web.WalletController;
import com.paylink.billercatalog.api.BillerCatalogService;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.BillerView;
import com.paylink.billercatalog.api.CreateBillerCommand;
import com.paylink.billercatalog.api.CreateServiceCommand;
import com.paylink.billercatalog.api.ProtocolType;
import com.paylink.billercatalog.api.ServiceFieldInput;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.common.Money;
import com.paylink.payment.api.InquiryView;
import com.paylink.payment.api.PaymentView;
import com.paylink.payment.web.InquiryController;
import com.paylink.payment.web.PaymentController;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base class for real API and PostgreSQL integration tests. Starts PostgreSQL
 * and RabbitMQ once per test JVM, runs Flyway migrations and boots the full app.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractIntegrationTest {

    private static final AtomicInteger PHONE_SEQ = new AtomicInteger(1000);
    private static final AtomicInteger BILLER_SEQ = new AtomicInteger(1);

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("public.ecr.aws/docker/library/postgres:16-alpine")
                    .asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("paylink")
            .withUsername("paylink")
            .withPassword("paylink_test_password");

    private static final RabbitMQContainer RABBIT = new RabbitMQContainer(
            DockerImageName.parse("public.ecr.aws/docker/library/rabbitmq:3.13-management-alpine")
                    .asCompatibleSubstituteFor("rabbitmq"));

    static {
        POSTGRES.start();
        RABBIT.start();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.rabbitmq.host", RABBIT::getHost);
        registry.add("spring.rabbitmq.port", RABBIT::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBIT::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBIT::getAdminPassword);
    }

    @Autowired
    protected TestRestTemplate rest;

    @Autowired
    protected BillerCatalogService billerCatalog;

    protected AccountView createCustomerWithBalance(String amount) {
        String phone = String.format("01099%06d", PHONE_SEQ.getAndIncrement());
        AccountController.RegisterRequest register = new AccountController.RegisterRequest(
                "Sara Ali", phone, null, "S3cret-pass", null);
        ResponseEntity<AccountView> created = rest.postForEntity(
                "/api/accounts/customers", register, AccountView.class);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        AccountView account = created.getBody();
        assertNotNull(account);

        if (new BigDecimal(amount).signum() > 0) {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Actor", "sara");
            WalletController.TopUpRequest topUp = new WalletController.TopUpRequest(
                    new BigDecimal(amount), TopUpSource.CARD, "4111111111111111", null);
            ResponseEntity<String> topUpResponse = rest.exchange(
                    "/api/wallets/" + account.walletId() + "/top-ups",
                    HttpMethod.POST,
                    new HttpEntity<>(topUp, headers),
                    String.class);
            assertEquals(HttpStatus.CREATED, topUpResponse.getStatusCode());
        }
        return account;
    }

    protected BillerServiceView createElectricityService() {
        String code = "ELC_" + BILLER_SEQ.getAndIncrement();
        BillerView biller = billerCatalog.createBiller(
                new CreateBillerCommand(code, "ElectroCo " + code, ProtocolType.REST_JSON), "admin");
        return billerCatalog.addService(biller.id(), new CreateServiceCommand(
                "Electricity",
                ServiceType.ELECTRICITY,
                Money.of("5.00"),
                Money.of("10000.00"),
                List.of(new ServiceFieldInput("meterNumber", "Meter number", "^[0-9]{8}$", true))),
                "admin");
    }

    protected InquiryView inquireElectricity(UUID accountId, long serviceId, String meterNumber) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Actor", "sara");
        InquiryController.InquiryRequest body = new InquiryController.InquiryRequest(
                accountId, serviceId, Map.of("meterNumber", meterNumber), null);
        ResponseEntity<InquiryView> response = rest.exchange(
                "/api/inquiries",
                HttpMethod.POST,
                new HttpEntity<>(body, headers),
                InquiryView.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return response.getBody();
    }

    protected ResponseEntity<PaymentView> pay(UUID accountId, String inquiryRef, String idempotencyKey) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Idempotency-Key", idempotencyKey);
        headers.set("X-Actor", "sara");
        PaymentController.PayRequest body = new PaymentController.PayRequest(accountId, null, inquiryRef);
        return rest.exchange(
                "/api/payments",
                HttpMethod.POST,
                new HttpEntity<>(body, headers),
                PaymentView.class);
    }

    protected WalletBalance getBalance(UUID walletId) {
        ResponseEntity<WalletBalance> response = rest.getForEntity(
                "/api/wallets/" + walletId + "/balance", WalletBalance.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        return response.getBody();
    }
}
