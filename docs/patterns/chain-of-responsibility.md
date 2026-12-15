# Pattern note: Chain of Responsibility (fraud checks)

- Author: Ahmed Mansour
- AI tool: Claude (Sonnet 5.5)

## Problem

Before the payment holds the money, it must pass four checks: the account is not blocked, the amount is between
5 and 10,000 EGP, the daily limit is not exceeded, and there are not more than 5 payments in 60 seconds. The rules
use numbers that an admin can change, the order matters (a blocked account must be refused first), and the next
phase may add a rule. A new rule must not force a change in the other rules or in the payment module.

## Code before

One class with one method, which every new rule makes longer:

```java
public class FraudChecker {
    public FraudResult check(UUID accountId, Money amount, UUID paymentId) {
        if (accounts.isBlocked(accountId)) {
            return FraudResult.rejected("ACCOUNT_BLOCKED", "Your account is blocked.");
        }
        if (amount.isLessThan(Money.of("5.00")) || amount.isGreaterThan(Money.of("10000.00"))) {
            return FraudResult.rejected("AMOUNT_OUT_OF_RANGE", "The amount is not allowed.");
        }
        Money limit = accounts.getAccount(accountId).verificationLevel() == VerificationLevel.VERIFIED
                ? Money.of("30000.00") : Money.of("5000.00");
        if (activity.countedAmount(accountId, startOfDay(), endOfDay(), paymentId).add(amount).isGreaterThan(limit)) {
            return FraudResult.rejected("DAILY_LIMIT_EXCEEDED", "Daily limit exceeded.");
        }
        if (activity.paymentsStartedSince(accountId, now().minusSeconds(60), paymentId) >= 5) {
            accounts.blockAccount(accountId, BlockSource.VELOCITY_RULE, "Too many payments", now().plusSeconds(600), "fraud");
            return FraudResult.rejected("VELOCITY_LIMIT", "Too many payments.");
        }
        return FraudResult.ok();
    }
}
```

Problems: the limits are written in the code (the brief wants them in configuration), the four rules cannot be
tested alone, and every new rule means editing the same method.

## AI refactoring prompt

```
Role: You are a Java developer who knows the GoF design patterns well.

Context: PayLink is a Spring Boot bill-payment backend. The class FraudChecker (attached) runs four checks before
a payment holds money: blocked account, single-payment limits, daily limit, velocity (more than 5 payments in
60 seconds blocks the account for 10 minutes). The limits must come from a ConfigProvider, because an admin can
change them at runtime.

Constraints:
- Refactor to the Chain of Responsibility pattern, with one class per rule.
- The service that builds the chain must be the only place that knows the order.
- Rules must not import Spring classes, so they can be unit tested with in-memory fakes.
- Beginner-friendly code. Do not add libraries.
- Say what could go wrong with your design (side effects, concurrency, database queries).

Output: the new classes, the code that builds the chain, and a list of risks.
```

## AI answer (summary)

The AI proposed an abstract class `FraudCheckHandler` with a `setNext` method and a final method `check`, which
calls the abstract method `evaluate` and continues to the next handler only when the rule passes. It made four
subclasses (`BlockedAccountRule`, `SingleLimitRule`, `DailyLimitRule`, `VelocityRule`), a class that builds the
chain (`FraudCheckServiceImpl`) and a small `PaymentActivity` interface, so that the rules do not talk to the
database directly. All limits are read from `ConfigProvider`.

## Critique of the answer

- **Right:** the chain makes each rule small and testable alone, and the order is in one place. Configuration is
  read on every call, so a changed limit is used at once (tested in `FraudRulesTest`).
- **Risky: a hidden side effect.** `VelocityRule` blocks the account inside a method that looks like a pure check.
  If the payment module throws an exception instead of saving the payment as Rejected, the transaction rolls back
  and the block disappears. We documented this in the class and in `docs/modules/accounts-and-fraud.md`.
- **Risky: concurrency.** The chain alone does not stop two payments of the same customer from passing the daily
  limit at the same moment, because the check reads first and the hold writes later. The AI did not mention it.
  We added `WalletService.runLocked`, and the payment module must run the fraud check and the hold inside it.
- **Wrong in the first test.** The AI's test for the maximum of 10,000 EGP used a BASIC account, but the daily
  limit of 5,000 rejects it first. We found it because the test failed, and fixed the test (a verified account).
- **Unnecessary?** An abstract class with a mutable `next` is more than a list of rules would need. We kept the
  GoF form because the brief asks for the pattern and because a rule can end the chain by itself.
- **Cost:** two extra database queries per payment (daily total and number of recent payments). We added the index
  `idx_payment_account_created`. The load test must show whether it is enough.

## Final code

- `src/main/java/com/paylink/fraud/application/FraudCheckHandler.java` (the chain)
- `src/main/java/com/paylink/fraud/application/BlockedAccountRule.java`, `SingleLimitRule.java`,
  `DailyLimitRule.java`, `VelocityRule.java` (the rules)
- `src/main/java/com/paylink/fraud/application/FraudCheckServiceImpl.java` (builds the chain)
- Tests: `src/test/java/com/paylink/fraud/FraudRulesTest.java`
