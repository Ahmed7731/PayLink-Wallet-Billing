package com.paylink.accounts;

import static com.paylink.support.ApiAssert.assertApiError;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.api.AccountBlockView;
import com.paylink.accounts.api.AccountType;
import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.BlockSource;
import com.paylink.accounts.api.RegisterCommand;
import com.paylink.accounts.api.VerificationLevel;
import com.paylink.accounts.api.VerificationRequestView;
import com.paylink.accounts.api.VerificationStatus;
import com.paylink.accounts.application.AccountServiceImpl;
import com.paylink.accounts.application.PasswordHasher;
import com.paylink.accounts.infrastructure.memory.InMemoryAccountStore;
import com.paylink.common.audit.InMemoryAuditRecorder;
import com.paylink.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccountServiceTest {

    private InMemoryAccountStore store;
    private InMemoryAuditRecorder audit;
    private MutableClock clock;
    private AccountServiceImpl service;

    @BeforeEach
    void setUp() {
        store = new InMemoryAccountStore();
        audit = new InMemoryAuditRecorder();
        clock = new MutableClock(Instant.parse("2026-12-10T10:00:00Z"));
        service = new AccountServiceImpl(store, audit, clock);
    }

    private RegisterCommand sara() {
        return new RegisterCommand("Sara Ali", "01012345678", "sara@example.com", "S3cret-pass", null);
    }

    @Test
    void newCustomerIsBasicAndGetsAWallet() {
        AccountView account = service.registerCustomer(sara());

        assertEquals(AccountType.CUSTOMER, account.type());
        assertEquals(VerificationLevel.BASIC, account.verificationLevel());
        assertNotNull(account.walletId());
        assertFalse(account.blocked());
        assertEquals(1, audit.entries().stream().filter(e -> e.action().equals("REGISTER_ACCOUNT")).count());
    }

    @Test
    void passwordIsStoredOnlyAsAHash() {
        AccountView account = service.registerCustomer(sara());
        String stored = store.findAccount(account.id()).orElseThrow().passwordHash();

        assertFalse(stored.contains("S3cret-pass"));
        assertTrue(PasswordHasher.matches("S3cret-pass", stored));
    }

    @Test
    void samePhoneCannotRegisterTwice() {
        service.registerCustomer(sara());
        assertApiError(409, "PHONE_ALREADY_USED", () -> service.registerCustomer(sara()));
    }

    @Test
    void invalidRegistrationDataIsRejected() {
        assertApiError(400, "NAME_REQUIRED", () -> service.registerCustomer(
                new RegisterCommand(" ", "01012345678", null, "S3cret-pass", null)));
        assertApiError(400, "INVALID_PHONE", () -> service.registerCustomer(
                new RegisterCommand("Sara", "12ab", null, "S3cret-pass", null)));
        assertApiError(400, "WEAK_PASSWORD", () -> service.registerCustomer(
                new RegisterCommand("Sara", "01012345678", null, "short", null)));
        assertApiError(400, "INVALID_EMAIL", () -> service.registerCustomer(
                new RegisterCommand("Sara", "01012345678", "not-an-email", "S3cret-pass", null)));
    }

    @Test
    void agentNeedsAShopNameAndHasNoVerificationLevel() {
        assertApiError(400, "SHOP_NAME_REQUIRED", () -> service.registerAgent(
                new RegisterCommand("Omar", "01112345678", null, "S3cret-pass", " ")));
        AccountView agent = service.registerAgent(
                new RegisterCommand("Omar", "01112345678", null, "S3cret-pass", "Omar Store"));

        assertEquals(AccountType.AGENT, agent.type());
        assertNull(agent.verificationLevel());
        assertEquals("Omar Store", agent.shopName());
    }

    @Test
    void unknownAccountIsNotFound() {
        assertApiError(404, "ACCOUNT_NOT_FOUND", () -> service.getAccount(java.util.UUID.randomUUID()));
    }

    @Test
    void approvedRequestRaisesTheCustomerToVerified() {
        AccountView account = service.registerCustomer(sara());
        VerificationRequestView request = service.requestVerification(account.id());
        assertEquals(VerificationStatus.PENDING, request.status());

        VerificationRequestView decided = service.approveVerification(request.id(), 1L, "admin");

        assertEquals(VerificationStatus.APPROVED, decided.status());
        assertEquals(VerificationLevel.VERIFIED, service.getAccount(account.id()).verificationLevel());
        assertEquals(1, service.listVerificationRequests(VerificationStatus.APPROVED).size());
        assertEquals(0, service.listVerificationRequests(VerificationStatus.PENDING).size());
    }

    @Test
    void rejectedRequestKeepsTheCustomerBasic() {
        AccountView account = service.registerCustomer(sara());
        VerificationRequestView request = service.requestVerification(account.id());

        service.rejectVerification(request.id(), null, "admin");

        assertEquals(VerificationLevel.BASIC, service.getAccount(account.id()).verificationLevel());
    }

    @Test
    void verificationRulesAreChecked() {
        AccountView account = service.registerCustomer(sara());
        VerificationRequestView request = service.requestVerification(account.id());

        assertApiError(409, "REQUEST_PENDING", () -> service.requestVerification(account.id()));
        service.approveVerification(request.id(), null, "admin");
        assertApiError(409, "REQUEST_ALREADY_DECIDED", () -> service.rejectVerification(request.id(), null, "admin"));
        assertApiError(409, "ALREADY_VERIFIED", () -> service.requestVerification(account.id()));
        assertApiError(404, "REQUEST_NOT_FOUND", () -> service.approveVerification(999, null, "admin"));
    }

    @Test
    void agentsCannotRequestVerification() {
        AccountView agent = service.registerAgent(
                new RegisterCommand("Omar", "01112345678", null, "S3cret-pass", "Omar Store"));
        assertApiError(409, "NOT_A_CUSTOMER", () -> service.requestVerification(agent.id()));
    }

    @Test
    void supportCanBlockAndUnblock() {
        AccountView account = service.registerCustomer(sara());

        AccountBlockView block = service.blockAccount(account.id(), BlockSource.SUPPORT, "Suspicious activity", null,
                "support1");
        assertTrue(block.active());
        assertTrue(service.isBlocked(account.id()));
        assertTrue(service.getAccount(account.id()).blocked());

        service.unblockAccount(account.id(), 2L, "Checked, all fine", "support1");

        assertFalse(service.isBlocked(account.id()));
        assertFalse(service.listBlocks(account.id()).get(0).active());
        assertTrue(audit.entries().stream().anyMatch(e -> e.action().equals("UNBLOCK_ACCOUNT")));
    }

    @Test
    void blockWithAnEndTimeExpiresByItself() {
        AccountView account = service.registerCustomer(sara());
        service.blockAccount(account.id(), BlockSource.VELOCITY_RULE, "Too many payments",
                clock.instant().plus(Duration.ofMinutes(10)), "fraud-rule");

        assertTrue(service.isBlocked(account.id()));
        clock.advance(Duration.ofMinutes(9));
        assertTrue(service.isBlocked(account.id()));
        clock.advance(Duration.ofMinutes(2));
        assertFalse(service.isBlocked(account.id()));
    }

    @Test
    void blockAndUnblockInputsAreChecked() {
        AccountView account = service.registerCustomer(sara());

        assertApiError(400, "REASON_REQUIRED",
                () -> service.blockAccount(account.id(), BlockSource.SUPPORT, " ", null, "support1"));
        assertApiError(400, "INVALID_END_TIME", () -> service.blockAccount(account.id(), BlockSource.SUPPORT, "x",
                clock.instant().minusSeconds(5), "support1"));
        assertApiError(409, "ACCOUNT_NOT_BLOCKED", () -> service.unblockAccount(account.id(), null, null, "support1"));
    }

    @Test
    void everyAdminActionIsAudited() {
        AccountView account = service.registerCustomer(sara());
        VerificationRequestView request = service.requestVerification(account.id());
        service.approveVerification(request.id(), 1L, "admin1");
        service.blockAccount(account.id(), BlockSource.SUPPORT, "Check", null, "support1");

        assertTrue(audit.entries().stream().anyMatch(e -> e.action().equals("VERIFICATION_APPROVED")
                && e.actorId().equals("admin1")));
        assertTrue(audit.entries().stream().anyMatch(e -> e.action().equals("BLOCK_ACCOUNT")
                && e.actorId().equals("support1")));
    }
}
