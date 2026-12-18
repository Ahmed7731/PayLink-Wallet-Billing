package com.paylink.reconciliation.domain;

import com.paylink.common.Money;
import com.paylink.reconciliation.api.DifferenceType;
import com.paylink.reconciliation.api.ReviewStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * One flagged difference between the settlement file and PayLink records (FR-26, hard case 7).
 * settlementRecordId is null for MISSING_IN_SETTLEMENT; paymentId is null for MISSING_IN_PAYLINK.
 */
public record ReconciliationDifference(
        long id,
        long settlementFileId,
        Long settlementRecordId,
        UUID paymentId,
        String billerReference,
        Money paylinkAmount,
        Money billerAmount,
        DifferenceType differenceType,
        ReviewStatus reviewStatus,
        Long reviewedBy,
        Instant createdAt
) {
}