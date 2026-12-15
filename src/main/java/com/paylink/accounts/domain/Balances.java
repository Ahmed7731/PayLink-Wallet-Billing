package com.paylink.accounts.domain;

import com.paylink.common.Money;

/** The sum of the ledger entries of a wallet, split by bucket. */
public record Balances(Money available, Money held) {
}
