# Pattern note: State (payment life cycle)

- Author: Ahmed Hassan
- AI tool: Instinct (Private Beta)

## Problem

A payment may only follow the arrows of section 2.5 of the brief. There are eight states and nine allowed
transitions. A payment in Completed, Rejected or Refunded must refuse every further change, because another change
would move money that has already been settled. The rule has to hold in four places at once: the flow that holds
the money, the late biller callback, the status query of an Unknown payment, and the reconciliation that arrives
days later. If the rule is a chain of `if` statements inside the payment service, each of those four callers can
forget one of them.

## Code before

One method that every new caller copies, with the allowed moves written as conditions:

```java
public void applyBillerAnswer(Payment payment, String answer) {
    if (payment.status() == PaymentStatus.SENT_TO_BILLER && answer.equals("CONFIRMED")) {
        payment.setStatus(PaymentStatus.COMPLETED);
    } else if (payment.status() == PaymentStatus.SENT_TO_BILLER && answer.equals("REFUSED")) {
        payment.setStatus(PaymentStatus.FAILED);
    } else if (payment.status() == PaymentStatus.UNKNOWN && answer.equals("CONFIRMED")) {
        payment.setStatus(PaymentStatus.COMPLETED);
    } else if (payment.status() == PaymentStatus.UNKNOWN && answer.equals("REFUSED")) {
        payment.setStatus(PaymentStatus.FAILED);
    }
    // and the same list again for the status query, and again for the callback
}
```

Problems: the list is written more than once, the "final" states are only protected by the fact that nobody wrote a
branch for them, and a new caller can add a transition that the brief does not allow.

## AI refactoring prompt

```
Role: You are a Java developer who knows the GoF design patterns well.

Context: PayLink is a Spring Boot bill-payment backend. A payment has the eight states of section 2.5 of the brief
(Initiated, FundsHeld, SentToBiller, Completed, Failed, Unknown, Rejected, Refunded) and exactly nine allowed
transitions. The transition is asked for by four different callers: the payment flow, a late biller callback, the
status query of an Unknown payment, and reconciliation.

Constraints:
- Refactor to the State pattern, one class per state, and the payment aggregate must not be able to reach another
  state any other way.
- Only the nine transitions of section 2.5 may exist. A refused transition must change nothing and must answer with
  the error code INVALID_PAYMENT_TRANSITION (409).
- No Spring code in the domain package, so the rule can be tested without a database.
- Beginner friendly. Do not add libraries.
- Say what could go wrong with your design (shared state, concurrency, persistence).

Output: the state classes, the method on the payment, and a list of risks.
```

## AI answer (summary)

The AI proposed an abstract class `PaymentState` that holds its `PaymentStatus`, its set of allowed next states and
whether it is final, with one small subclass per state (`InitiatedState`, `FundsHeldState`, `SentToBillerState`,
`CompletedState`, `FailedState`, `UnknownState`, `RejectedState`, `RefundedState`). The instances are immutable and
created once, and `PaymentState.of(status)` is the only factory. The aggregate method
`Payment.transitionTo(target, reason, now)` asks the state of the current status, and throws
`ApiException.conflict("INVALID_PAYMENT_TRANSITION", ...)` when the move is not allowed. The answer also listed the
risks: shared mutable state, the missing database lock, and the danger of putting side effects in the state classes.

## Critique of the answer

- **Right:** the nine arrows live in one small class each, and the caller cannot go around them: `Payment` is a
  record, so the only way to get a payment in another state is `transitionTo`. The whole rule is tested in one
  parameterized test that walks all 64 pairs of states and finds exactly nine allowed ones.
- **Risky, and the AI named it:** the state objects must be immutable. It made them stateless singletons, which is
  safe because the status and the set of next states are `final`.
- **Risky, and the AI named it:** the pattern checks the rule but does not stop two callers at the same time. A
  callback and a status query could both read `SentToBiller` and both try to complete the payment. The fix is
  outside the pattern: `JdbcPaymentStore.lockPayment` reads the row with `SELECT ... FOR UPDATE` inside the
  transaction of the change, so the second caller reads `Completed` and its transition is refused.
- **Wrong in the first version, found by a test:** the payment row kept the reason of a failure but lost the reason
  of a rejection, so a customer whose wallet was too small saw an empty reason. `Rejected` is a state of its own, so
  the reason belongs to it too. The test `aWalletThatIsTooSmallIsRejectedAndTheBillerIsNotCalled` found it.
- **Not in the pattern:** the money. The state classes only say which states are allowed. Capturing the hold,
  releasing it and crediting the fee are in `PaymentServiceImpl`, so a state cannot write a ledger row by accident.
- **Cost:** eight small classes and a factory instead of one list. We kept it because the brief asks for the
  pattern and because the list would be written four times otherwise.

## Final code

- `src/main/java/com/paylink/payment/domain/PaymentState.java` (the abstract state, the nine transitions and the
  factory)
- `src/main/java/com/paylink/payment/domain/InitiatedState.java`, `FundsHeldState.java`, `SentToBillerState.java`,
  `CompletedState.java`, `FailedState.java`, `UnknownState.java`, `RejectedState.java`, `RefundedState.java`
- `src/main/java/com/paylink/payment/domain/Payment.java` (`transitionTo` is the only way to change the status)
- `src/main/java/com/paylink/payment/application/PaymentServiceImpl.java` (the callers: flow, callback, status
  query)
- Tests: `src/test/java/com/paylink/payment/PaymentStateMachineTest.java`
