# Architecture overview (text for the final report)

This text is written to be copied into the architecture chapter of the final report (the limit is 15 pages for the
whole report). The diagram is `docs/design/architecture.puml`. Numbers that still have to be measured are marked.

## 1. Style

PayLink is a **modular monolith** (ADR 0001). One Spring Boot application (Java 21) contains eight modules: Accounts
and Wallet, Biller Catalog, Payment Processing, Biller Integration, Fees and Commissions, Fraud Checks, Notifications
and Reconciliation. Each module has its own package, its own tests and a public `api` package. One PostgreSQL 16
database (27 tables, Flyway migrations V1 to V7) and one RabbitMQ broker run next to the application in docker compose,
together with the mock billers (ElectroCo, AquaCo, TopUpNet).

We chose this style over a layered monolith (no boundaries, so a new biller could touch everything) and over
microservices (a saga for every hold and capture, and eight services to deploy for a team of four with 16 days).
Notifications and Reconciliation, which do not need an answer at once, are event-driven.

## 2. How modules communicate (ADR 0002)

- **Questions that need an answer** are direct calls through the `api` interface of the other module: the payment
  asks Fraud Checks, Fees, the Wallet and the Biller adapters. The fraud check and the hold run in one locked step
  (`WalletService.runLocked`), so two payments of one customer cannot both pass the daily limit.
- **Things that can happen later** are events: `PaymentCompleted`, `PaymentFailed`, `PaymentUnknown`,
  `PaymentRefunded` and `SettlementFileReceived`. They are sent to the broker after the transaction commits.
  Notifications and Reconciliation have their own queues, retry a message 3 times and then use a dead-letter queue.
- `ModuleBoundaryTest` fails the build if a module imports anything except the `api` package of another module.

## 3. Data (ADR 0003)

Each table has one owner module and only the owner writes it. The ledger is written only by `WalletService`. A balance is
never stored: it is the sum of the ledger entries, in two buckets (available and held). Every ledger entry has an audit
record saved in the same transaction. Money is `numeric(19,2)` in the database and `BigDecimal` in the code.
The only cross-module read is the read-only query of Fraud Checks on the payment table.

## 4. Design patterns

| Pattern | Used for | Folder |
|---|---|---|
| Chain of Responsibility | the four fraud rules | `fraud/application` |
| State | the payment life cycle of section 2.5 | `payment` |
| Strategy | fixed, percentage, tiered and promotion fees | `fees` |
| Adapter and Factory | one adapter per biller and the factory that chooses it | `billerintegration` |
| Observer | notifications that react to payment events | `common/events`, `notifications` |
| Command (extra) | repeated status queries | `billerintegration` |

## 5. Quality attributes (details in `docs/quality-analysis.md`)

- **Correctness.** The wallet row is locked with `SELECT ... FOR UPDATE`, and hold, capture and release can be repeated
  safely. Hard case 4 was tested with 2 and with 20 simultaneous holds on PostgreSQL: exactly the affordable number
  succeeded and the balance never went below zero.
- **Performance.** The target is 100 payments per second for 1 minute. The estimate is about 100 to 400 payments in
  progress at the same time, because a payment waits for its biller. The design never keeps a database transaction open
  while waiting for a biller. The measured result comes from the load test (to be added from the test chapter).
- **Availability.** A biller has a 10-second timeout and a slow biller must not use the threads of the others. A payment
  never depends on the broker. The risk is that an event is lost if the broker is down at that moment, until an outbox table
  is added.
- **Modifiability.** A new biller is one adapter, one registration and configuration rows. Limits, fees and timeouts are rows
  of `config_setting`, changed with `PUT /api/config/{key}` without a redeploy.

## 6. Known limits

- One application instance and one database: a restart loses no payment state, but there is no failover.
- No login: the header `X-Actor` is the identity written to the audit log.
- Events are not stored before they are sent (no outbox yet).
