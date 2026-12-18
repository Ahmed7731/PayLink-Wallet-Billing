# Quality analysis: performance, availability and modifiability

Architecture of ADR 0001 (modular monolith with events). Numbers marked "estimate" or "target" are not measured yet.
The load test (100 payments per second for 1 minute) replaces them with measured values in the final report.

## Performance (target: 100 payments per second for 1 minute)

- **Time goes to the biller, not to our code.** The number of payments in progress is the rate times the time of one
  payment. ElectroCo (about 1 second) gives about 100 at the same time, AquaCo (2 to 4 seconds) gives 200 to 400
  (estimate). The default Tomcat pool of 200 threads is too small for AquaCo-heavy traffic. The first things to try are
  `spring.threads.virtual.enabled=true` (Java 21) or a larger pool.
- **No database transaction while waiting for a biller.** The hold is committed first, the biller is called, and a
  new short transaction saves the result. With about 4 transactions of about 10 ms per payment (estimate) the
  average use is about 4 connections, so the pool of 20 (`DB_POOL_SIZE`) leaves a large margin.
- **The wallet lock is per wallet.** `SELECT ... FOR UPDATE` makes two payments of one wallet wait a few
  milliseconds. Other wallets do not wait. The existing 2- and 20-request tests use an in-memory fixture. The Compose smoke test adds a two-request PostgreSQL check; use its actual CI result in the report.
- **Weak point.** A balance is a sum over the ledger rows of the wallet. The index `idx_ledger_wallet_bucket` keeps it
  fast today. If the load test shows a problem, a stored balance changed in the same transaction is the fix.

## Availability

- **A biller outage stays inside its adapter.** The 10-second timeout makes the payment Unknown and the hold stays,
  so no money is lost. Each adapter needs its own limit of parallel calls (a bulkhead), so a slow AquaCo cannot use
  the threads that ElectroCo needs (NFR-3).
- **Notifications and reconciliation cannot stop a payment.** They run from events sent after the commit. If the SMS
  provider is down the payment is still Completed and the message is retried 3 times (hard case 5).
- **Single points of failure.** One application and one database. Payments and notifications already saved in PostgreSQL survive a restart. A message not yet accepted by the broker can still be lost. We accept this for Phase 2 and the pipeline has a rollback step.
- **Risk.** If the broker is down at the moment of the commit, the event is lost until an outbox table exists (ADR 0004).

## Modifiability

- **A new biller** is one adapter, one registration in the factory and configuration rows, with no change in other
  modules (hard case 8). The ElectroCo v2 change touches only the ElectroCo integration.
- **Business rules are data.** Limits, fees and timeouts are rows of `config_setting`, changed with
  `PUT /api/config/{key}` and used by the next call, without a redeploy (FR-24).
- **Boundaries are tested.** `ModuleBoundaryTest` fails the build if a module imports more than the `api` package of
  another module.
- **Cost of the choice.** All modules share one schema, so a table change needs the owner and the readers (only Fraud
  Checks reads `payment`) to change together.
