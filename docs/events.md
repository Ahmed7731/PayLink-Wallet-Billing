# Event contracts

Events are small records that implement `DomainEvent` (package `com.paylink.common.events`). A module announces
an event with `EventPublisher.publish(event)`. The event type (the class name) is the routing key when the events
go through the broker (ADR 0004). Money is a plain number in JSON, for example `352.50`. Times are ISO 8601 text.
Publish an event only after the database transaction has been committed.

| Event type | Sent by | Meaning | Listeners |
|---|---|---|---|
| `PaymentCompleted` | Payment Processing | the payment reached Completed | Notifications (receipt SMS and push) |
| `PaymentFailed` | Payment Processing | the payment became Failed | Notifications (SMS with the reason) |
| `PaymentUnknown` | Payment Processing | the biller did not answer in time, the money stays held | Payment API (`statusMessage`; no SMS or push) |
| `PaymentRefunded` | Payment Processing | a failed payment was refunded, the hold was released | Notifications |
| `SettlementFileReceived` | Biller Integration | a settlement file of a biller arrived | Reconciliation |

## Payloads

```json
{
  "type": "PaymentCompleted",
  "paymentId": "5f0c9d2e-3b1a-4c7e-9a55-0d7d3c9f1a11",
  "reference": "PL-5F0C9D2E",
  "accountId": "a3a4b8f2-1c0e-4a52-8f54-77c5e1d2b9aa",
  "billAmount": 350.00,
  "totalAmount": 352.50,
  "billerCode": "ELECTROCO",
  "occurredAt": "2026-12-10T10:15:30Z"
}
```

| Event | Fields |
|---|---|
| `PaymentCompleted` | `paymentId`, `reference`, `accountId`, `billAmount`, `totalAmount`, `billerCode`, `occurredAt` |
| `PaymentFailed` | `paymentId`, `reference`, `accountId`, `billAmount`, `totalAmount`, `reason`, `occurredAt` |
| `PaymentUnknown` | `paymentId`, `reference`, `accountId`, `occurredAt` |
| `PaymentRefunded` | `paymentId`, `reference`, `accountId`, `amount`, `occurredAt` |
| `SettlementFileReceived` | `settlementFileId`, `billerId`, `businessDate`, `occurredAt` |

## Rules for listeners

- The same event can arrive twice (the broker delivers at least once). A listener must give the same result for
  the second copy, for example by checking that the notification for this payment and event already exists.
- A listener must not call back into the module that sent the event inside the same transaction.
- To add an event: add a record in `com.paylink.common.events`, add a row to this page, and tell the listeners.

## Broker topology

Defined in `com.paylink.common.events.broker.BrokerTopology` and declared when the application starts
(`BrokerConfiguration`).

| Name | Kind | Receives |
|---|---|---|
| `paylink.events` | topic exchange | every event. The routing key is the event type. |
| `paylink.notifications` | queue of the Notifications module | `PaymentCompleted`, `PaymentFailed`, `PaymentUnknown`, `PaymentRefunded` |
| `paylink.reconciliation` | queue of the Reconciliation module | `SettlementFileReceived` |
| `paylink.events.dlx` and `paylink.dead-letters` | dead-letter exchange and queue | messages that a listener refused after 3 tries |

How events get there: a module calls `EventPublisher.publish(event)`. `SpringEventPublisher` publishes it inside the
application and `RabbitEventForwarder` sends it to the broker after the database transaction has been committed
(or at once when there is no transaction). If the broker is down the error is logged and the payment is not affected,
but the event is lost until an outbox table is added (ADR 0004).

`NotificationRabbitListener` maps completed and failed events to the local observer; Unknown and Refunded are ignored for SMS/push. `ReconciliationRabbitListener` processes settlement files. Notifications persist rendered text, attempts and delivery status before the retry scheduler reads them.

A listener method takes one event class as its parameter. Messages are JSON, and only classes of the package
`com.paylink.common.events` are accepted. A listener that throws is retried 3 times (`application.yml`) and then
the message goes to the dead-letter queue. Management page of the broker: `http://localhost:15672`
(user `paylink`, password `paylink_dev_password`).

