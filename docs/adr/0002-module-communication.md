# ADR 0002: How modules communicate

- Status: accepted
- Date: 2026-12

## Context

In the payment flow of section 2.2 of the brief, the payment module needs an answer before it can continue:
may this customer pay (fraud checks), how much is the fee, is there enough money (wallet), what did the biller say.
Other things can happen a moment later: the SMS and push message, the reconciliation report.

## Options

| | A. Direct calls through `api` interfaces | B. Events only | C. REST calls between modules |
|---|---|---|---|
| Answer needed now | yes, normal Java return value or exception | no, the caller cannot wait for the answer | yes, but slower and needs error handling for the network |
| Same database transaction | yes | no | no |
| Coupling | the caller knows an interface | the caller does not know the receivers | the caller knows a URL and a JSON format |
| Failure of the receiver | the caller sees the exception | the sender is not affected | timeouts and retries needed |
| Testing | simple (in-memory implementations) | needs a bus in the test | needs a server in the test |

## Decision

- **Synchronous questions** use direct calls through the `api` package of the other module (option A): wallet
  (`WalletService`), fraud checks (`FraudCheckService`), fees, biller adapters.
- **Things that may happen later** use events (option B): `PaymentCompleted`, `PaymentFailed`, `PaymentUnknown`,
  `PaymentRefunded`, `SettlementFileReceived`. The sender calls `EventPublisher.publish`. Step 1 keeps the events
  inside the application. Step 2 sends them through the broker (ADR 0004). The contracts are in `docs/events.md`.
- REST between modules (option C) is not used, because all modules run in one process.
- A module never imports the `application`, `domain`, `infrastructure` or `web` package of another module.
  `ModuleBoundaryTest` fails the build if it does.

## Consequences

- The payment module can run the fraud check and the hold in one locked step with `WalletService.runLocked`.
- A broken notification can never undo a payment: consumers of events are separate from the payment transaction.
- Events must be sent after the database transaction is committed, otherwise a rolled-back payment could be
  announced. The publisher of events (payment module) is responsible for this.
