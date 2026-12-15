package com.paylink.accounts.api;

import com.paylink.common.Money;
import java.util.UUID;

/** The two balances of a wallet, both computed from ledger entries. */
public record WalletBalance(UUID walletId, Money available, Money held) {
}
