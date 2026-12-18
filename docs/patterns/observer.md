# Pattern note: Observer (Notifications)


## 1. The problem

When a payment reaches a final state, several things must happen: an SMS, a push message, and later
reports and audit. If Payment Processing calls each of them directly:

- the payment code knows about the SMS and push providers;
- a provider that throws can break the payment or its rollback;
- adding email means editing the payment code again.

## 2. The code before

```java
class PaymentService {
    void complete(Payment payment) {
        payment.setState(State.COMPLETED);
        paymentRepository.save(payment);
        smsClient.send(payment.accountId(), "Payment of " + payment.amount() + " is complete");
        pushClient.send(payment.accountId(), "Payment of " + payment.amount() + " is complete");
    }
}
```

## 3. The prompt and the AI answer

Tool: Claude (Sonnet 5.5), 15 December 2026.

```
Role: You are a senior Java developer refactoring a payment service.

Context: PayLink is a Spring Boot bill-payment backend. When a payment reaches Completed or Failed,
the customer must get an SMS and a push message. The code below calls both providers directly.

Constraints:
- Apply the Observer pattern.
- A failing provider must never roll back or fail the payment.
- No message is sent while a payment is Unknown.
- The payment code must not know which observers exist.

Output: the refactored code and one short paragraph on the trade-offs.

[the code from section 2]
```

Key parts of the answer:

```java
interface PaymentObserver { void onPaymentEvent(PaymentEvent event); }

record PaymentEvent(String paymentId, String accountId, State state, BigDecimal amount) {}

class PaymentEventPublisher {
    private final List<PaymentObserver> observers = new ArrayList<>();

    void subscribe(PaymentObserver observer) { observers.add(observer); }

    void publish(PaymentEvent event) {
        for (PaymentObserver observer : observers) {
            try {
                observer.onPaymentEvent(event);
            } catch (RuntimeException ex) {
                log.warn("Observer failed", ex);
            }
        }
    }
}

class NotificationObserver implements PaymentObserver {
    public void onPaymentEvent(PaymentEvent event) {
        if (event.state() == State.UNKNOWN) return;
        smsClient.send(event.accountId(), message(event));
        pushClient.send(event.accountId(), message(event));
    }
}

class PaymentService {
    void complete(Payment payment) {
        payment.setState(State.COMPLETED);
        paymentRepository.save(payment);
        publisher.publish(PaymentEvent.of(payment));
    }
}
```

The trade-off paragraph said the payment code is now decoupled from the providers, and that the
observers run synchronously, so a slow provider still slows the payment.

## 4. Critique of the answer

The structure is right: a publisher, an observer interface, an event, and payment code that only
publishes. These parts of the answer were not good enough and are different in our final code:

| Problem in the answer | Effect | What our code does |
|---|---|---|
| SMS and push are sent one after the other inside one observer | If the SMS call throws, the push message is never sent | `NotificationService` makes one notification per channel and catches a send failure for each |
| The observer list is a plain `ArrayList` | A Spring singleton can be called from several threads, so subscribing during a publish can fail | `CopyOnWriteArrayList` in `PaymentEventPublisher` |
| No protection against a replayed event | The same event delivered twice sends two messages | `alreadyNotified` in `NotificationService`, covered by `DuplicateEventTest` |
| A failed send is lost | The customer never hears about the payment | A notification has a status (PENDING, SENT, UNDELIVERED) and `RetryPolicy`: 3 retries, then UNDELIVERED |
| `publish` runs right after `save`, with no word about the transaction | If `complete` is `@Transactional`, the message can go out before the commit, and a rollback leaves the customer with a message for a payment that did not happen | Not solved here. Payments must publish after the commit (open item for the team) |

Two limits remain and are known:

- The call is synchronous. The brief moves Notifications to a broker, which is not done yet.
- Notifications are kept in memory, so retries are lost on restart until they are stored in the
  database or the broker.

## 5. The final code

| Observer role | Class |
|---|---|
| Subject | `com.paylink.notifications.domain.PaymentEventPublisher` |
| Observer interface | `com.paylink.notifications.domain.PaymentObserver` |
| Concrete observer | `com.paylink.notifications.domain.NotificationService` |
| Event | `com.paylink.notifications.domain.PaymentEvent` |

Payment Processing only calls `publisher.publish(PaymentEvent.completed(...))` after saving the
state. Tests: `PaymentEventPublisherTest`, `NotificationServiceTest`, `NotificationRetryTest`,
`DuplicateEventTest`, `HardCase5SmsDownTest`.
