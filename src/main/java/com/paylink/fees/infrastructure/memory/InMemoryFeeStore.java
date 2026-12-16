package com.paylink.fees.infrastructure.memory;

import com.paylink.fees.application.FeeStore;
import com.paylink.fees.domain.Commission;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.Promotion;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Keeps fee rules, promotions and commissions in memory. For unit tests: it is not a Spring bean.
 */
public class InMemoryFeeStore implements FeeStore {

    private final Map<Long, FeeRule> rules = new ConcurrentHashMap<>();
    private final Map<Long, Promotion> promotions = new ConcurrentHashMap<>();
    private final Map<UUID, Commission> commissions = new ConcurrentHashMap<>();
    private final AtomicLong promotionIds = new AtomicLong(1);

    public void putRule(FeeRule rule) {
        rules.put(rule.billerServiceId(), rule);
    }

    public Promotion addPromotion(long billerId, LocalDate start, LocalDate end, boolean active) {
        Promotion promotion = new Promotion(promotionIds.getAndIncrement(), billerId, start, end, active);
        promotions.put(promotion.id(), promotion);
        return promotion;
    }

    @Override
    public Optional<FeeRule> findRuleForService(long billerServiceId) {
        return Optional.ofNullable(rules.get(billerServiceId));
    }

    @Override
    public Optional<Promotion> findPromotionFor(long billerId, LocalDate day) {
        return promotions.values().stream()
                .filter(p -> p.billerId() == billerId && p.active())
                .filter(p -> !day.isBefore(p.startDate()) && !day.isAfter(p.endDate()))
                .findFirst();
    }

    @Override
    public Optional<Commission> findCommission(UUID paymentId) {
        return Optional.ofNullable(commissions.get(paymentId));
    }

    @Override
    public boolean insertCommissionIfAbsent(Commission commission) {
        return commissions.putIfAbsent(commission.paymentId(), commission) == null;
    }
}
