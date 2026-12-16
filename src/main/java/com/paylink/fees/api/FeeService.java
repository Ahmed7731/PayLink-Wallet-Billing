package com.paylink.fees.api;

import com.paylink.billercatalog.api.ServiceType;
import com.paylink.common.Money;
import java.util.UUID;

/**
 * Public interface of the fees and commissions module (FR-16, FR-17).
 *
 * The fee comes from the row of fee_rule for the service. When the service has no row yet, the default rule of its
 * service type is used with the values of config_setting, so the four prices of section 2.6 of the brief are data,
 * not code. An active promotion for the biller sets the fee to 0.00.
 */
public interface FeeService {

    /** The bill, the fee and the total for one amount. Nothing is saved and no money moves. */
    FeeQuote quote(long billerId, long billerServiceId, ServiceType serviceType, Money billAmount);

    /** The share of the fee that belongs to an agent, for example 40% of 2.50 = 1.00. */
    Money commissionOn(Money feeAmount);

    /**
     * Saves the commission of a completed agent payment once. A payment without an agent, or with a fee of 0.00,
     * has no commission. Calling it twice returns the first commission with newRecord false.
     */
    CommissionCredit recordCommission(UUID paymentId, UUID agentId, Money feeAmount, String actor);
}
