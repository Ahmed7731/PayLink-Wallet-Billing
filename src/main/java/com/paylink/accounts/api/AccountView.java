package com.paylink.accounts.api;

import java.time.Instant;
import java.util.UUID;

/** What other modules and the API may know about an account. It never contains the password hash. */
public record AccountView(UUID id, AccountType type, String name, String phone, String email,
                          VerificationLevel verificationLevel, String shopName, UUID walletId, boolean blocked,
                          Instant createdAt) {
}
