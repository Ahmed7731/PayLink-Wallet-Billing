package com.paylink.accounts;

import com.paylink.accounts.api.AccountService;
import com.paylink.accounts.api.WalletService;
import com.paylink.accounts.application.AccountServiceImpl;
import com.paylink.accounts.application.AccountStore;
import com.paylink.accounts.application.CardGateway;
import com.paylink.accounts.application.WalletServiceImpl;
import com.paylink.accounts.application.WalletStore;
import com.paylink.common.audit.AuditRecorder;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Connects the plain Java services of the accounts module to their storage.
 */
@Configuration
public class AccountsConfiguration {

    @Bean
    public WalletService walletService(WalletStore store, AuditRecorder audit, CardGateway cards, Clock clock) {
        return new WalletServiceImpl(store, audit, cards, clock);
    }

    @Bean
    public AccountService accountService(AccountStore store, AuditRecorder audit, Clock clock) {
        return new AccountServiceImpl(store, audit, clock);
    }
}
