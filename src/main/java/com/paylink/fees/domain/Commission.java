package com.paylink.fees.domain;

import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/** The commission of one completed payment. Stored in the table commission, one row per payment. */
public record Commission(long id, UUID paymentId, UUID agentId, Money amount, Instant createdAt) {
}
