# Quality analysis: performance, availability and modifiability

This page analyses the architecture of ADR 0001 (modular monolith with events). The numbers marked "target" or
"estimate" are not measured yet. The load test (100 payments per second for 1 minute) must replace them with
measured values in the final report.

## Performance (target: 100 payments per second for 1 minute)

- **Where the time goes.** A payment waits for the biller, not for our code. By Little's law the number of
  payments in progress is the rate times the time of one payment: 100 per second times about 1 second for
  ElectroCo is about 100 payments in progress, and 100 per second times 2 to 4 seconds for AquaCo is 200 to
  400 (estimate). The web server must be able to wait for that many calls at once. The default Tomcat pool of 200
  threads is too small for AquaCo-heavy traffic. The first things to try in the load test are the setting
  `spring.threads.virtual.enabled=true` (Java 21) or a larger thread pool.
- **Never wait for a biller inside a database transaction.** The payment module saves the hold and commits, then
  calls the biller, then opens a new short transaction for the result. The database connection is then busy for
  a few milliseconds per step. At 100 payments per second with about 4 short transactions of about 10 ms each
  (estimate) the average use is about 4 connections, so a pool of 20 (`DB_POOL_SIZE`) leaves a large margin.
- **The wallet lock is per wallet.** `SELECT ... FOR UPDATE` on one wallet row makes two payments of the same wallet
  wait for each other for a few milliseconds. Payments of different wallets do not wait. Hard case 4 is solved by
  this lock and was tested with 2 and with 20 threads against PostgreSQL.
- **Known weak point.** A balance is a sum over the ledger rows of the wallet. The index
  `idx_ledger_wallet_bucket` makes it fast today, but it grows with the history of the wallet. If the load test
  shows it, the fix is a stored balance that is changed in the same transaction as each ledger entry.

## Availability

- **A biller outage stays inside its adapter.** Each biller call has a 10-second timeout. After it, the payment
  becomes Unknown and the hold stays, so no money is lost. To protect the other billers, each biller adapter must
  use its own limit of parallel calls (a bulkhead). Otherwise a slow AquaCo could use all threads and stop
  ElectroCo payments (NFR-3).
- **Notifications and reconciliation cannot stop a payment.** They run from events after the payment is saved
  (ADR 0002 and ADR 0004). If the SMS provider is down, the payment is still Completed and the message is retried
  3 times (hard case 5).
- **Single points of failure.** One application container and one PostgreSQL container. A restart of the
  application loses nothing, because every payment state is in the database and Unknown payments are re-queried
  from it. The database is accepted as a single point of failure for Phase 2. The rollback step of the pipeline is
  the recovery path.
- **Risk.** If the broker is down when a payment completes, the event is lost until an outbox table is added
  (ADR 0004).

## Modifiability

- **A new biller** is one new adapter, one registration in the factory and configuration rows. No other module
  changes (hard case 8). The ElectroCo v2 change request (new field names, piasters, signed requests) is meant to
  change only the ElectroCo integration.
- **Business rules are data.** Limits, fees, timeouts and retry delays are rows of `config_setting` and are read on
  every call, so an admin changes them without a redeploy (FR-24).
- **Boundaries are tested.** `ModuleBoundaryTest` fails the build when a module imports anything except the `api`
  package of another module.
- **Cost of the choice.** The modules share one database schema, so a table change needs the owner module and the
  modules that read it (only Fraud Checks reads `payment`) to change together.
