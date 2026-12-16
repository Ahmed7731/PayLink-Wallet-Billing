package com.paylink.fees.application;

import com.paylink.billercatalog.api.ServiceType;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.paylink.common.audit.AuditRecorder;
import com.paylink.common.config.ConfigProvider;
import com.paylink.fees.api.CommissionCredit;
import com.paylink.fees.api.FeeQuote;
import com.paylink.fees.api.FeeService;
import com.paylink.fees.domain.Commission;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeStrategy;
import com.paylink.fees.domain.FeeStrategyFactory;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

/**
 * The fee and commission rules (FR-16, FR-17). No Spring code, so it can be tested without a database.
 */
public class FeeServiceImpl implements FeeService {

    /** Promotion dates are days in Cairo, like the daily limit of the fraud rules (decision A-18). */
    public static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private final FeeStore store;
    private final FeeRuleResolver rules;
    private final FeeStrategyFactory strategies;
    private final ConfigProvider config;
    private final AuditRecorder audit;
    private final Clock clock;

    public FeeServiceImpl(FeeStore store, FeeRuleResolver rules, FeeStrategyFactory strategies, ConfigProvider config,
                          AuditRecorder audit, Clock clock) {
        this.store = store;
        this.rules = rules;
        this.strategies = strategies;
        this.config = config;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public FeeQuote quote(long billerId, long billerServiceId, ServiceType serviceType, Money billAmount) {
        if (billAmount == null || !billAmount.isPositive()) {
            throw ApiException.badRequest("INVALID_AMOUNT", "The bill amount must be greater than 0");
        }
        FeeRule rule = rules.forService(billerServiceId, serviceType);
        boolean promotion = store.findPromotionFor(billerId, today()).isPresent();
        FeeStrategy strategy = promotion ? strategies.forPromotion() : strategies.forRule(rule);
        Money fee = strategy.fee(billAmount, rule);
        return new FeeQuote(billAmount, fee, billAmount.add(fee), strategy.type().name(), promotion);
    }

    @Override
    public Money commissionOn(Money feeAmount) {
        if (feeAmount == null || !feeAmount.isPositive()) {
            return Money.ZERO;
        }
        BigDecimal rate = new BigDecimal(config.get("commission.rate").trim());
        return new Money(feeAmount.amount().multiply(rate));
    }

    @Override
    public CommissionCredit recordCommission(UUID paymentId, UUID agentId, Money feeAmount, String actor) {
        if (agentId == null) {
            return new CommissionCredit(Money.ZERO, false);
        }
        Optional<Commission> existing = store.findCommission(paymentId);
        if (existing.isPresent()) {
            return new CommissionCredit(existing.get().amount(), false);
        }
        Commission candidate = new Commission(0, paymentId, agentId, commissionOn(feeAmount), clock.instant());
        boolean created = store.insertCommissionIfAbsent(candidate);
        Money amount = store.findCommission(paymentId).map(Commission::amount).orElse(candidate.amount());
        if (created) {
            audit.record("PAYMENT", actor, "RECORD_COMMISSION", "commission", paymentId.toString(),
                    "Commission of " + amount + " for agent " + agentId);
        }
        return new CommissionCredit(amount, created);
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(CAIRO));
    }
}
