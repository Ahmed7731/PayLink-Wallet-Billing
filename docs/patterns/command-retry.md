# Pattern note: Command (status re-query after 1, 5 and 15 minutes)

- Author: Mark Emad
- AI tool: Instinct (Private Beta)

## Problem

FR-13 says that a payment which stays Unknown after a biller timeout must be re-queried after 1, 5 and 15 minutes.
The re-query must ask the biller for the current status, complete the payment if the biller now confirms, fail and
refund the hold if the biller refuses, and keep the payment Unknown with the hold still in place if the answer is
still inconclusive. Every attempt must be recorded, because support needs to know whether the retry ran and what it
answered.

Without the pattern, the listener that reacts to `PaymentUnknown` would schedule three lambdas, each lambda would
call `PaymentService.queryStatus`, and the attempt number, scheduled time and result would be lost. The delays would
be hard-coded, the listener could not be tested without a real scheduler, and a repeated event would be invisible.

## Code before

A representative pre-refactor shape — the listener schedules the same lambda three times:

```java
@EventListener
public void onPaymentUnknown(PaymentUnknown event) {
    scheduler.schedule(() -> paymentService.queryStatus(event.paymentId(), "retry-1"),
            Duration.ofMinutes(1));
    scheduler.schedule(() -> paymentService.queryStatus(event.paymentId(), "retry-2"),
            Duration.ofMinutes(5));
    scheduler.schedule(() -> paymentService.queryStatus(event.paymentId(), "retry-3"),
            Duration.ofMinutes(15));
}
```

Problems: the three delays are written in code instead of configuration, there is no attempt number or result
record, a payment that is no longer Unknown is queried anyway, and exceptions from one retry are not visible in any
table.

## AI refactoring prompt

```text
Role: You are a Java developer who knows the GoF design patterns well.

Context: PayLink is a Spring Boot bill-payment backend. When a payment becomes Unknown, a PaymentUnknown event is
published. FR-13 requires a status re-query after 1, 5 and 15 minutes. The delays come from config_setting through
ConfigProvider (key unknown.retry_minutes, default 1,5,15). Each attempt must be recorded in status_query_retry with
payment id, attempt number, scheduled time, executed time and result.

Constraints:
- Refactor to the Command pattern. Each scheduled retry is an object with an execute() method.
- A RetryScheduler interface must schedule a command for a given Instant, so tests can use a manual scheduler.
- The command must skip a payment that is no longer Unknown, catch ApiException and record IGNORED_<code>, and
  record the final status or ERROR in the recorder.
- The listener must be the only place that reads the retry delays and creates the three commands.
- No Spring code in the command class itself.
- Beginner friendly. Do not add libraries.
- Say what could go wrong with your design (duplicate events, restart, persistence, clock, concurrent attempts).

Output: the command interface, the command class, the scheduler interface, the listener, the recorder and a list
of risks.
```

## AI answer (summary)

The AI proposed `RetryCommand` with `execute()`, and `StatusQueryRetry` as