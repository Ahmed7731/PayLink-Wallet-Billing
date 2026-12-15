package com.paylink.accounts.api;

import com.paylink.common.Money;
import java.util.UUID;

/**
 * A top-up of a wallet. For CARD give the card number, for AGENT_CASH give the id of the agent who took the cash.
 */
public record TopUpCommand(UUID walletId, Money amount, TopUpSource source, String cardNumber, UUID agentId,
                           String actor) {
}
