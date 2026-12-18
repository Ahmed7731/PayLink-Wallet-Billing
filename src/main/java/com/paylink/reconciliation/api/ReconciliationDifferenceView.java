package com.paylink.reconciliation.api;

import com.paylink.common.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * One flagged difference for support review (FR-26, hard case 7).
 * settlementRecordId is null for MISSING_IN_SETTLEMENT.
 * paymentId is null for MISSING_IN_PAYLINK.
 */
public record ReconciliationDifferenceView(
        long id,
        Long settlementRecordId,
        UUID paymentId,
        String billerReference,
        Money paylinkAmount,
        Money billerAmount,
        DifferenceType differenceType,
        ReviewStatus reviewStatus,
        Instant createdAt
) {
}