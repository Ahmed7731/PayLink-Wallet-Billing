package com.paylink.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.billercatalog.api.ServiceType;
import com.paylink.common.Money;
import com.paylink.fees.api.CommissionCredit;
import com.paylink.fees.api.FeeQuote;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeStrategy;
import com.paylink.fees.domain.FeeStrategyFactory;
import com.paylink.fees.domain.FeeStrategyType;
import com.paylink.support.PaymentFixture;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The four prices of section 2.6 of the brief and the agent commission (FR-16, FR-17).
 */
class FeeStrategyTest {

    private static final long BILLER = 1L;
    private static final long SERVICE = 1L;

    private final FeeStrategyFactory factory = new FeeStrategyFactory();
    private PaymentFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new PaymentFixture();
    }

    private static FeeRule rule(FeeStrategyType type) {
        switch (type) {
            case FIXED:
                return new FeeRule(1, SERVICE, type, Money.of("2.50"), null, null, null, null, null);
            case PERCENTAGE:
                return new FeeRule(1, SERVICE, type, null, new BigDecimal("0.0150"), Money.of("1.00"), null, null,
                        null);
            case TIERED:
                return new FeeRule(1, SERVICE, type, null, null, null, Money.of("200.00"), Money.of("2.00"),
                        Money.of("4.00"));
            default:
                throw new IllegalStateException("unexpected " + type);
        }
    }

    @Test
    void electricityAndWaterCostTwoFiftyWhateverTheBill() {
        FeeStrategy fixed = factory.forRule(rule(FeeStrategyType.FIXED));

        assertEquals(Money.of("2.50"), fixed.fee(Money.of("350.00"), rule(FeeStrategyType.FIXED)));
        assertEquals(Money.of("2.50"), fixed.fee(Money.of("5.00"), rule(FeeStrategyType.FIXED)));
    }

    @Test
    void thePercentageFeeHasAMinimumOfOnePound() {
        FeeStrategy percentage = factory.forRule(rule(FeeStrategyType.PERCENTAGE));

        assertEquals(Money.of("1.00"), percentage.fee(Money.of("50.00"), rule(FeeStrategyType.PERCENTAGE)),
                "1.5% of 50.00 is 0.75, so the minimum of 1.00 is used");
        assertEquals(Money.of("1.50"), percentage.fee(Money.of("100.00"), rule(FeeStrategyType.PERCENTAGE)));
        assertEquals(Money.of("15.00"), percentage.fee(Money.of("1000.00"), rule(FeeStrategyType.PERCENTAGE)));
    }

    @Test
    void thePercentageFeeIsRoundedHalfUpToTwoDecimals() {
        FeeStrategy percentage = factory.forRule(rule(FeeStrategyType.PERCENTAGE));

        assertEquals(Money.of("2.00"), percentage.fee(Money.of("133.33"), rule(FeeStrategyType.PERCENTAGE)),
                "1.99995 is rounded half up to 2.00");
    }

    @Test
    void theTieredFeeUsesTheLowerPriceUpToTheThreshold() {
        FeeStrategy tiered = factory.forRule(rule(FeeStrategyType.TIERED));

        assertEquals(Money.of("2.00"), tiered.fee(Money.of("200.00"), rule(FeeStrategyType.TIERED)));
        assertEquals(Money.of("2.00"), tiered.fee(Money.of("150.00"), rule(FeeStrategyType.TIERED)));
        assertEquals(Money.of("4.00"), tiered.fee(Money.of("200.01"), rule(FeeStrategyType.TIERED)));
    }

    @Test
    void aPromotionMakesTheFeeZero() {
        fixture.feeStore.addPromotion(BILLER, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), true);

        FeeQuote quote = fixture.fees.quote(BILLER, SERVICE, ServiceType.ELECTRICITY, Money.of("350.00"));

        assertTrue(quote.promotionApplied());
        assertEquals(Money.ZERO, quote.feeAmount());
        assertEquals(Money.of("350.00"), quote.totalAmount());
    }

    @Test
    void aPromotionOutsideItsDatesIsIgnored() {
        fixture.feeStore.addPromotion(BILLER, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), true);

        FeeQuote quote = fixture.fees.quote(BILLER, SERVICE, ServiceType.ELECTRICITY, Money.of("350.00"));

        assertFalse(quote.promotionApplied());
        assertEquals(Money.of("2.50"), quote.feeAmount());
        assertEquals(Money.of("352.50"), quote.totalAmount());
    }

    @Test
    void aRuleInTheTableWinsOverTheDefaultOfTheServiceType() {
        fixture.feeStore.putRule(new FeeRule(7, SERVICE, FeeStrategyType.FIXED, Money.of("3.75"), null, null, null,
                null, null));

        FeeQuote quote = fixture.fees.quote(BILLER, SERVICE, ServiceType.ELECTRICITY, Money.of("100.00"));

        assertEquals(Money.of("3.75"), quote.feeAmount());
        assertEquals("FIXED", quote.strategy());
    }

    @Test
    void everyServiceTypeHasADefaultRuleFromTheConfiguration() {
        assertEquals(Money.of("2.50"),
                fixture.fees.quote(BILLER, SERVICE, ServiceType.WATER, Money.of("350.00")).feeAmount());
        assertEquals(Money.of("1.50"),
                fixture.fees.quote(BILLER, SERVICE, ServiceType.MOBILE, Money.of("100.00")).feeAmount());
        assertEquals(Money.of("2.00"),
                fixture.fees.quote(BILLER, SERVICE, ServiceType.INTERNET, Money.of("200.00")).feeAmount());
        assertEquals(Money.of("4.00"),
                fixture.fees.quote(BILLER, SERVICE, ServiceType.INTERNET, Money.of("201.00")).feeAmount());
    }

    @Test
    void theCommissionIsFortyPercentOfTheFeeNotOfTheBill() {
        assertEquals(Money.of("1.00"), fixture.fees.commissionOn(Money.of("2.50")));
        assertEquals(Money.ZERO, fixture.fees.commissionOn(Money.ZERO));
    }

    @Test
    void theCommissionOfAPaymentIsRecordedOnce() {
        UUID payment = UUID.randomUUID();
        UUID agent = UUID.randomUUID();

        CommissionCredit first = fixture.fees.recordCommission(payment, agent, Money.of("2.50"), "payment-service");
        CommissionCredit again = fixture.fees.recordCommission(payment, agent, Money.of("2.50"), "payment-service");

        assertEquals(Money.of("1.00"), first.amount());
        assertTrue(first.newRecord());
        assertFalse(again.newRecord(), "the second call must not credit the agent again");
        assertEquals(Money.of("1.00"), again.amount());
    }

    @Test
    void aPaymentWithoutAnAgentHasNoCommission() {
        CommissionCredit credit = fixture.fees.recordCommission(UUID.randomUUID(), null, Money.of("2.50"),
                "payment-service");

        assertEquals(Money.ZERO, credit.amount());
        assertFalse(credit.newRecord());
    }
}
