package com.paylink.accounts.domain;

import com.paylink.accounts.api.AccountType;
import com.paylink.accounts.api.VerificationLevel;
import java.time.Instant;
import java.util.UUID;

/** A customer or an agent. Stored in the table account. */
public record Account(UUID id, AccountType type, String name, String phone, String email, String passwordHash,
                      VerificationLevel verificationLevel, String shopName, Instant createdAt) {

    public Account withVerificationLevel(VerificationLevel level) {
        return new Account(id, type, name, phone, email, passwordHash, level, shopName, createdAt);
    }
}
