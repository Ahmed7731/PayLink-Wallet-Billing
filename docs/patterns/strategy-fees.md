# Pattern note: Strategy (service fees and commission)

- Author: Ahmed Hassan
- AI tool: Instinct (Private Beta)

## Problem

The brief prices four kinds of bill differently: electricity and water cost a fixed 2.50 EGP, a mobile top-up costs
1.5% of the amount with a minimum of 1.00 EGP, internet costs 2.00 EGP up to 200.00 EGP and 4.00 EGP above it, and
an active promotion makes the fee 0.00 for one biller. The agent commission is 40% of the fee that was charged, not
of the bill. The values must be configuration, because an admin changes them without a redeploy (FR-24), and a new
pricing rule must not touch the payment flow.

## Code before

One method that every new pricing rule makes longer, with the amounts written in the code:

```java
public Money fee(ServiceType type, Money bill) {
    if (type == ServiceType.ELECTRICITY || type == ServiceType.WATER) {
        return Money.of("2.50");
    }
    if (type == ServiceType.MOBILE) {
        Money fee = bill.multiply(0.015);
        return fee.isLessThan(Money.of("1.00")) ? Money.of("1.00") : fee;
    }
    if (type == ServiceType.INTERNET) {
        return bill.isGreaterThan(Money.of("200.00")) ? Money.of("4.00") : Money.of("2.00");
    }
    throw new IllegalArgumentException("unknown type");
}
```

Problems: the amounts are in the code, a promotion needs a special case in the middle of the method, the rounding
rule is hidden in `multiply(0.015)` on a `double`, and the method cannot be tested one rule at a time.

## AI refactoring prompt

```
Role: You are a Java developer who knows the GoF design patterns well.

Context: PayLink is a Spring Boot bill-payment backend. The service fee depends on the service: fixed 2.50 EGP for
electricity and water, 1.5% with a 1.00 EGP minimum for a mobile top-up, 2.00 EGP up to 200.00 EGP and 4.00 EGP above
it for internet, and 0.00 during a promotion. Every value comes from the table config_setting or from the row of
fee_rule of the service. The agent commission is 40% of the fee.

Constraints:
- Refactor to the Strategy pattern, one class per pricing rule, and a promotion that does not change the three rules.
- Money must use the existing com.paylink.common.Money (BigDecimal), never float or double.
- The fee must be rounded to two decimals half up, and the minimum is applied after the rounding.
- No Spring code in the domain package, so each rule can be tested alone.
- Beginner friendly. Do not add libraries.
- Say what could go wrong with your design (rounding, boundary values, promotion dates, configuration changes).

Output: the strategy classes, the factory, and a list of risks.
```

## AI answer (summary)

The AI proposed an interface `FeeStrategy` with `type()` and `fee(billAmount, rule)`, three implementations
(`FixedFeeStrategy`, `PercentageFeeStrategy`, `TieredFeeStrategy`) and a fourth (`PromotionFeeStrategy`) that answers
0.00. A `FeeStrategyFactory` maps the `strategy_type` column to the implementation, and `FeeServiceImpl` chooses the
promotion strategy when the `promotion` table has a row for the biller that covers today in Cairo. The rule itself
comes from `fee_rule`, or from the default of the service type built from `config_setting`. The risks it named:
rounding order, the boundary of the tiered rule, the promotion dates and the time zone.

## Critique of the answer

- **Right:** each rule is a class with one method, and the four prices of section 2.6 are data, not code. The
  promotion is a strategy of its own, so it does not touch the other three.
- **Wrong in the first test.** My first rounding test used 33.33 EGP and expected 0.50. That is 1.5% of 33.33, but
  0.50 is below the minimum of 1.00, so the rule answers 1.00 and the test was wrong, not the rule. The corrected
  test uses 133.33 EGP, where 1.99995 rounds half up to 2.00 and the minimum does not apply. The order is: multiply,
  round half up to two decimals, then apply the minimum (decision D-06).
- **Risky, and the AI named it:** the boundary of the tiered rule. "200.00 or less" means the threshold amount
  itself uses the lower fee, so the comparison is `isGreaterThan(threshold)`, not `isGreaterThanOrEqual`. The test
  checks 200.00 and 200.01.
- **Risky, and the AI named it:** the promotion dates and the time zone. The fee module uses the Africa/Cairo day,
  like the daily limit of the fraud rules (decision A-18), and both the start and the end date are included.
- **A gap in the answer:** it did not say what happens when a service has no row in `fee_rule`. We made the default
  rule of the service type read `config_setting`, so a new service still gets the right price and the four values of
  the brief stay in one place.
- **Cost:** four small classes and a factory. The gain is that the commission is one line
  (`fee * commission.rate`, rounded half up), and a new rule is one class and one case in the factory.

## Final code

- `src/main/java/com/paylink/fees/domain/FeeStrategy.java` (the interface)
- `src/main/java/com/paylink/fees/domain/FixedFeeStrategy.java`, `PercentageFeeStrategy.java`,
  `TieredFeeStrategy.java`, `PromotionFeeStrategy.java` (the rules)
- `src/main/java/com/paylink/fees/domain/FeeStrategyFactory.java` (the only place that knows the mapping)
- `src/main/java/com/paylink/fees/application/FeeRuleResolver.java` (the row of `fee_rule`, or the default from
  configuration), `FeeServiceImpl.java` (the quote and the commission)
- Tests: `src/test/java/com/paylink/fees/FeeStrategyTest.java`
