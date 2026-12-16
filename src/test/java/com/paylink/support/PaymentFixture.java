package com.paylink.support;

import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.RegisterCommand;
import com.paylink.accounts.api.TopUpCommand;
import com.paylink.accounts.api.TopUpSource;
import com.paylink.accounts.api.WalletService;
import com.paylink.accounts.api.WalletType;
import com.paylink.accounts.application.AccountServiceImpl;
import com.paylink.accounts.domain.Wallet;
import com.paylink.accounts.infrastructure.memory.InMemoryAccountStore;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.BillerView;
import com.paylink.billercatalog.api.CreateBillerCommand;
import com.paylink.billercatalog.api.CreateServiceCommand;
import com.paylink.billercatalog.api.ProtocolType;
import com.paylink.billercatalog.api.ServiceFieldInput;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.billercatalog.application.BillerCatalogServiceImpl;
import com.paylink.billercatalog.infrastructure.memory.InMemoryCatalogStore;
import com.paylink.common.Money;
import com.paylink.common.audit.InMemoryAuditRecorder;
import com.paylink.fees.api.FeeService;
import com.paylink.fees.application.FeeRuleResolver;
import com.paylink.fees.application.FeeServiceImpl;
import com.paylink.fees.domain.FeeStrategyFactory;
import com.paylink.fees.infrastructure.memory.InMemoryFeeStore;
import com.paylink.fraud.api.FraudCheckService;
import com.paylink.fraud.api.FraudResult;
import com.paylink.payment.application.PaymentEventPublisher;
import com.paylink.payment.application.PaymentServiceImpl;
import com.paylink.payment.infrastructure.memory.InMemoryPaymentStore;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A payment service on in-memory storage, with a real wallet, a real catalog, real fee rules and a biller the test
 * controls. Every module keeps its real service, so the test exercises the calls between the modules.
 */
public class PaymentFixture {

    public final InMemoryCatalogStore catalogStore = new InMemoryCatalogStore();
    public final InMemoryFeeStore feeStore = new InMemoryFeeStore();
    public final InMemoryPaymentStore paymentStore = new InMemoryPaymentStore();
    public final InMemoryAuditRecorder audit = new InMemoryAuditRecorder();
    public final MutableClock clock = new MutableClock(Instant.parse("2026-12-15T10:00:00Z"));
    public final FakeConfigProvider config = new FakeConfigProvider();
    public final WalletFixture wallets = new WalletFixture();
    public final InMemoryAccountStore accountStore = new InMemoryAccountStore();
    public final FakeBillerGateway billers = new FakeBillerGateway();
    public final CapturingEventPublisher events = new CapturingEventPublisher();

    public final AccountServiceImpl accounts = new AccountServiceImpl(accountStore, audit, clock);
    public final BillerCatalogServiceImpl catalog = new BillerCatalogServiceImpl(catalogStore, audit);
    public final FeeService fees = new FeeServiceImpl(feeStore, new FeeRuleResolver(feeStore, config),
            new FeeStrategyFactory(), config, audit, clock);

    /** The fraud answer of the flow. A test replaces it to check the rejected path. */
    public FraudCheckService fraud = context -> FraudResult.ok();

    public final PaymentServiceImpl payments = new PaymentServiceImpl(paymentStore, catalog, fees, wallets.service,
            accounts, context -> fraud.check(context), billers, new PaymentEventPublisher(events, clock), audit,
            config, clock);

    private final AtomicInteger phones = new AtomicInteger(1);

    /** A customer with a wallet that already holds the given amount. */
    public AccountView customer(String balance) {
        String phone = String.format("0100000%04d", phones.getAndIncrement());
        AccountView account = accounts.registerCustomer(new RegisterCommand("Sara Ali", phone, null, "S3cret-pass",
                null));
        wallets.store.addWallet(new Wallet(account.walletId(), account.id(), WalletType.CUSTOMER, "EGP"));
        if (!Money.of(balance).isZero()) {
            wallets.service.topUp(new TopUpCommand(account.walletId(), Money.of(balance), TopUpSource.CARD,
                    "4111111111111111", null, "test"));
        }
        return account;
    }

    /** An agent with an empty wallet. */
    public AccountView agent() {
        String phone = String.format("0110000%04d", phones.getAndIncrement());
        AccountView account = accounts.registerAgent(new RegisterCommand("Omar", phone, null, "S3cret-pass",
                "Omar Store"));
        wallets.store.addWallet(new Wallet(account.walletId(), account.id(), WalletType.AGENT, "EGP"));
        return account;
    }

    /** ElectroCo with one electricity service that needs an eight digit meter number. */
    public BillerServiceView electricityService() {
        BillerView biller = catalog.createBiller(new CreateBillerCommand("ELECTROCO", "ElectroCo",
                ProtocolType.REST_JSON), "admin1");
        return catalog.addService(biller.id(), new CreateServiceCommand("Electricity", ServiceType.ELECTRICITY,
                Money.of("5.00"), Money.of("10000.00"),
                List.of(new ServiceFieldInput("meterNumber", "Meter number", "^[0-9]{8}$", true))), "admin1");
    }

    /** TopUpNet with one mobile service, where the customer types the amount. */
    public BillerServiceView mobileService() {
        BillerView biller = catalog.createBiller(new CreateBillerCommand("TOPUPNET", "TopUpNet",
                ProtocolType.ASYNC_REST_JSON), "admin1");
        return catalog.addService(biller.id(), new CreateServiceCommand("Mobile top-up", ServiceType.MOBILE,
                Money.of("5.00"), Money.of("1000.00"),
                List.of(new ServiceFieldInput("phoneNumber", "Phone number", "^01[0-9]{9}$", true))), "admin1");
    }

    public Money available(AccountView account) {
        return wallets.service.getBalance(account.walletId()).available();
    }

    public Money held(AccountView account) {
        return wallets.service.getBalance(account.walletId()).held();
    }

    public Money feeIncome() {
        return wallets.service.getBalance(WalletService.FEE_INCOME_WALLET_ID).available();
    }
}
