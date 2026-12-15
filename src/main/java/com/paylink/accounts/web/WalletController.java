package com.paylink.accounts.web;

import com.paylink.accounts.api.AccountService;
import com.paylink.accounts.api.AccountType;
import com.paylink.accounts.api.LedgerEntryView;
import com.paylink.accounts.api.TopUpCommand;
import com.paylink.accounts.api.TopUpSource;
import com.paylink.accounts.api.WalletBalance;
import com.paylink.accounts.api.WalletService;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Wallet balance, transaction history and top-ups (FR-3, FR-4).
 */
@RestController
@RequestMapping("/api/wallets")
public class WalletController {

    /** Body of a top-up. Use CARD with a cardNumber, or AGENT_CASH with the agentId of the agent. */
    public record TopUpRequest(BigDecimal amount, TopUpSource source, String cardNumber, UUID agentId) {
    }

    private final WalletService wallets;
    private final AccountService accounts;

    public WalletController(WalletService wallets, AccountService accounts) {
        this.wallets = wallets;
        this.accounts = accounts;
    }

    @GetMapping("/{walletId}/balance")
    public WalletBalance balance(@PathVariable("walletId") UUID walletId) {
        return wallets.getBalance(walletId);
    }

    @GetMapping("/{walletId}/transactions")
    public List<LedgerEntryView> transactions(@PathVariable("walletId") UUID walletId,
                                              @RequestParam(value = "page", defaultValue = "0") int page,
                                              @RequestParam(value = "size", defaultValue = "20") int size) {
        return wallets.getHistory(walletId, page, size);
    }

    @PostMapping("/{walletId}/top-ups")
    @ResponseStatus(HttpStatus.CREATED)
    public LedgerEntryView topUp(@PathVariable("walletId") UUID walletId, @RequestBody TopUpRequest request,
                                 @RequestHeader(value = "X-Actor", defaultValue = "api") String actor) {
        if (request.source() == TopUpSource.AGENT_CASH) {
            if (request.agentId() == null) {
                throw ApiException.badRequest("AGENT_REQUIRED", "A cash top-up needs the agent who took the cash");
            }
            if (accounts.getAccount(request.agentId()).type() != AccountType.AGENT) {
                throw ApiException.badRequest("NOT_AN_AGENT", "The account " + request.agentId() + " is not an agent");
            }
        }
        return wallets.topUp(new TopUpCommand(walletId, Money.ofExact(request.amount()), request.source(),
                request.cardNumber(), request.agentId(), actor));
    }
}
