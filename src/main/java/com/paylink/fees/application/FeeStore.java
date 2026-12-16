package com.paylink.fees.application;

import com.paylink.fees.domain.Commission;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.Promotion;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * Storage of the fees and commissions module (tables fee_rule, promotion and commission).
 * The database version is the owner of these tables (ADR 0003); the in-memory version is for unit tests.
 */
public interface FeeStore {

    Optional<FeeRule> findRuleForService(long billerServiceId);

    /** The promotion of the biller that covers the given day, when it is active and the day is inside it. */
    Optional<Promotion> findPromotionFor(long billerId, LocalDate day);

    Optional<Commission> findCommission(UUID paymentId);

    /** Saves the commission unless the payment already has one. Returns true when this call saved it. */
    boolean insertCommissionIfAbsent(Commission commission);
}
