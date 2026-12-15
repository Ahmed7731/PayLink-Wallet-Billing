package com.paylink.accounts.web;

import com.paylink.accounts.api.AccountBlockView;
import com.paylink.accounts.api.AccountService;
import com.paylink.accounts.api.AccountView;
import com.paylink.accounts.api.BlockSource;
import com.paylink.accounts.api.RegisterCommand;
import com.paylink.accounts.api.VerificationRequestView;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registration, verification requests and account blocks.
 * The header X-Actor says who made the call and is written to the audit log.
 */
@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    /** Body of the registration calls. shopName is only used for agents. */
    public record RegisterRequest(String name, String phone, String email, String password, String shopName) {
    }

    /** Body of the block call. Without minutes the block lasts until support unblocks the account. */
    public record BlockRequest(String reason, Integer minutes) {
    }

    /** Body of the unblock call. */
    public record UnblockRequest(String reason, Long staffUserId) {
    }

    private final AccountService accounts;
    private final Clock clock;

    public AccountController(AccountService accounts, Clock clock) {
        this.accounts = accounts;
        this.clock = clock;
    }

    @PostMapping("/customers")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountView registerCustomer(@RequestBody RegisterRequest request) {
        return accounts.registerCustomer(toCommand(request));
    }

    @PostMapping("/agents")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountView registerAgent(@RequestBody RegisterRequest request) {
        return accounts.registerAgent(toCommand(request));
    }

    @GetMapping("/{accountId}")
    public AccountView getAccount(@PathVariable("accountId") UUID accountId) {
        return accounts.getAccount(accountId);
    }

    @PostMapping("/{accountId}/verification-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public VerificationRequestView requestVerification(@PathVariable("accountId") UUID accountId) {
        return accounts.requestVerification(accountId);
    }

    @PostMapping("/{accountId}/block")
    public AccountBlockView block(@PathVariable("accountId") UUID accountId, @RequestBody BlockRequest request,
                                  @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        Instant until = request.minutes() == null ? null : clock.instant().plus(Duration.ofMinutes(request.minutes()));
        return accounts.blockAccount(accountId, BlockSource.SUPPORT, request.reason(), until, actor);
    }

    @PostMapping("/{accountId}/unblock")
    public void unblock(@PathVariable("accountId") UUID accountId, @RequestBody UnblockRequest request,
                        @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        accounts.unblockAccount(accountId, request.staffUserId(), request.reason(), actor);
    }

    @GetMapping("/{accountId}/blocks")
    public List<AccountBlockView> blocks(@PathVariable("accountId") UUID accountId) {
        return accounts.listBlocks(accountId);
    }

    private static RegisterCommand toCommand(RegisterRequest r) {
        return new RegisterCommand(r.name(), r.phone(), r.email(), r.password(), r.shopName());
    }
}
