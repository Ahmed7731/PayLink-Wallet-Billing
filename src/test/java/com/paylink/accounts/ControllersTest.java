package com.paylink.accounts;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.TopUpSource;
import com.paylink.accounts.api.VerificationStatus;
import com.paylink.accounts.application.AccountServiceImpl;
import com.paylink.accounts.infrastructure.memory.InMemoryAccountStore;
import com.paylink.accounts.web.AccountController;
import com.paylink.accounts.web.AccountController.BlockRequest;
import com.paylink.accounts.web.AccountController.RegisterRequest;
import com.paylink.accounts.web.AccountController.UnblockRequest;
import com.paylink.accounts.web.VerificationController;
import com.paylink.accounts.web.WalletController;
import com.paylink.accounts.web.WalletController.TopUpRequest;
import com.paylink.common.ApiException;
import com.paylink.common.web.ApiExceptionHandler;
import com.paylink.support.WalletFixture;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Calls the controllers directly (no web server), to check how requests are turned into service calls.
 */
class ControllersTest {

    private WalletFixture fixture;
    private AccountServiceImpl accounts;
    private AccountController accountController;
    private VerificationController verificationController;
    private WalletController walletController;

    @BeforeEach
    void setUp() {
        fixture = new WalletFixture();
        accounts = new AccountServiceImpl(new InMemoryAccountStore(), fixture.audit, fixture.clock);
        accountController = new AccountController(accounts, fixture.clock);
        verificationController = new VerificationController(accounts);
        walletController = new WalletController(fixture.service, accounts);
    }

    private AccountView registerSara() {
        return accountController.registerCustomer(
                new RegisterRequest("Sara Ali", "01012345678", null, "S3cret-pass", null));
    }

    @Test
    void registrationAndLookupWork() {
        AccountView sara = registerSara();
        assertEquals(sara.id(), accountController.getAccount(sara.id()).id());
        AccountView agent = accountController.registerAgent(
                new RegisterRequest("Omar", "01112345678", null, "S3cret-pass", "Omar Store"));
        assertEquals("Omar Store", agent.shopName());
    }

    @Test
    void verificationFlowThroughTheControllers() {
        AccountView sara = registerSara();
        long requestId = accountController.requestVerification(sara.id()).id();

        assertEquals(1, verificationController.list(VerificationStatus.PENDING).size());
        verificationController.approve(requestId, new VerificationController.DecisionRequest(null), "admin1");

        assertEquals(1, verificationController.list(null).size());
        assertEquals(VerificationStatus.APPROVED, verificationController.list(null).get(0).status());
    }

    @Test
    void blockWithMinutesGetsAnEndTimeAndBlockWithoutMinutesDoesNot() {
        AccountView sara = registerSara();

        var timed = accountController.block(sara.id(), new BlockRequest("Check", 15), "support1");
        assertEquals(fixture.clock.instant().plus(Duration.ofMinutes(15)), timed.blockedUntil());

        accountController.unblock(sara.id(), new UnblockRequest("ok", 3L), "support1");
        var open = accountController.block(sara.id(), new BlockRequest("Check again", null), "support1");

        assertEquals(null, open.blockedUntil());
        assertEquals(2, accountController.blocks(sara.id()).size());
    }

    @Test
    void cardTopUpThroughTheController() {
        UUID wallet = fixture.walletWithBalance("0.00");
        var entry = walletController.topUp(wallet,
                new TopUpRequest(new BigDecimal("150.50"), TopUpSource.CARD, "4111111111111111", null), "sara");

        assertEquals("150.50", entry.amount().amount().toPlainString());
        assertEquals("150.50", walletController.balance(wallet).available().amount().toPlainString());
        assertEquals(1, walletController.transactions(wallet, 0, 20).size());
    }

    @Test
    void cashTopUpNeedsARealAgent() {
        UUID wallet = fixture.walletWithBalance("0.00");
        AccountView sara = registerSara();
        AccountView agent = accountController.registerAgent(
                new RegisterRequest("Omar", "01112345678", null, "S3cret-pass", "Omar Store"));

        assertApiError(400, "AGENT_REQUIRED", () -> walletController.topUp(wallet,
                new TopUpRequest(new BigDecimal("10.00"), TopUpSource.AGENT_CASH, null, null), "agent"));
        assertApiError(400, "NOT_AN_AGENT", () -> walletController.topUp(wallet,
                new TopUpRequest(new BigDecimal("10.00"), TopUpSource.AGENT_CASH, null, sara.id()), "agent"));
        walletController.topUp(wallet,
                new TopUpRequest(new BigDecimal("10.00"), TopUpSource.AGENT_CASH, null, agent.id()), "agent");

        assertEquals("10.00", walletController.balance(wallet).available().amount().toPlainString());
    }

    @Test
    void moreThanTwoDecimalsIsRefused() {
        UUID wallet = fixture.walletWithBalance("0.00");
        assertApiError(400, "INVALID_AMOUNT", () -> walletController.topUp(wallet,
                new TopUpRequest(new BigDecimal("10.005"), TopUpSource.CARD, "4111111111111111", null), "sara"));
    }

    @Test
    void errorsBecomeJsonWithTheRightStatus() {
        ApiExceptionHandler handler = new ApiExceptionHandler();

        ResponseEntity<Map<String, Object>> conflict =
                handler.handleApiException(ApiException.conflict("INSUFFICIENT_FUNDS", "No money"));
        ResponseEntity<Map<String, Object>> bad = handler.handleIllegalArgument(new IllegalArgumentException("bad"));

        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals("INSUFFICIENT_FUNDS", conflict.getBody().get("error"));
        assertEquals("No money", conflict.getBody().get("message"));
        assertEquals(HttpStatus.BAD_REQUEST, bad.getStatusCode());
        assertTrue(bad.getBody().containsKey("error"));
    }
}
