# Event contracts

Events are small records that implement `DomainEvent` (package `com.paylink.common.events`). A module announces
an event with `EventPublisher.publish(event)`. The event type (the class name) is the routing key when the events
go through the broker (ADR 0004). Money is a plain number in JSON, for example `352.50`. Times are ISO 8601 text.
Publish an event only after the database transaction has been committed.

| Event type | Sent by | Meaning | Listeners |
|---|---|---|---|
| `PaymentCompleted` | Payment Processing | the payment reached Completed | Notifications (receipt SMS and push) |
| `PaymentFailed` | Payment Processing | the payment became Failed | Notifications (SMS with the reason) |
| `PaymentUnknown` | Payment Processing | the biller did not answer in time, the money stays held | Notifications (message "being processed") |
| `PaymentRefunded` | Payment Processing | a failed payment was refunded, the hold was released | Notifications |
| `SettlementFileReceived` | Biller Integration | a settlement file of a biller arrived | Reconciliation |

## Payloads

```json
{
  "type": "PaymentCompleted",
  "paymentId": "5f0c9d2e-3b1a-4c7e-9a55-0d7d3c9f1a11",
  "reference": "PL-5F0C9D2E",
  "accountId": "a3a4b8f2-1c0e-4a52-8f54-77c5e1d2b9aa",
  "totalAmount": 352.50,
  "billerCode": "ELECTROCO",
  "occurredAt": "2026-12-10T10:15:30Z"
}
```

| Event | Fields |
|---|---|
| `PaymentCompleted` | `paymentId`, `reference`, `accountId`, `totalAmount`, `billerCode`, `occurredAt` |
| `PaymentFailed` | `paymentId`, `reference`, `accountId`, `reason`, `occurredAt` |
| `PaymentUnknown` | `paymentId`, `reference`, `accountId`, `occurredAt` |
| `PaymentRefunded` | `paymentId`, `reference`, `accountId`, `amount`, `occurredAt` |
| `SettlementFileReceived` | `settlementFileId`, `billerId`, `businessDate`, `occurredAt` |

## Rules for listeners

- The same event can arrive twice (the broker delivers at least once). A listener must give the same result for
  the second copy, for example by checking that the notification for this payment and event already exists.
- A listener must not call back into the module that sent the event inside the same transaction.
- To add an event: add a record in `com.paylink.common.events`, add a row to this page, and tell the listeners.
