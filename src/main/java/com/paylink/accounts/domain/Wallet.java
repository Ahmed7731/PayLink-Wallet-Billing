package com.paylink.accounts.domain;

import com.paylink.accounts.api.WalletType;
import java.util.UUID;

/** A wallet in EGP. System wallets have no account. Stored in the table wallet. */
public record Wallet(UUID id, UUID accountId, WalletType type, String currency) {
}
