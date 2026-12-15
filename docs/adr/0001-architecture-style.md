# ADR 0001: Architecture style

- Status: accepted
- Date: 2026-12
- Decided by: the team (written by the architecture lead)

## Context

PayLink must be correct with money, easy to extend with new billers, and able to handle 100 payments per second.
The team has 4 people, about 16 days and one deployable stack in docker compose. The brief asks for a layered or
hexagonal modular monolith first, and then at least Notifications and Reconciliation in an event-driven or
service-based style.

## Options

| | A. Layered monolith | B. Modular monolith with events | C. Microservices |
|---|---|---|---|
| Structure | packages by layer (controller, service, repository) | one package per module with a public `api` package, events for the slow parts | one service and one database per module |
| Performance | fast, all calls in one process | fast, same as A for the payment flow | extra network call for every wallet, fee or fraud step |
| Availability | one failure can stop everything | a slow or failing consumer (notifications) cannot stop a payment | best isolation, but 8 things to keep running |
| Modifiability | weak: any class can use any other class | good: a new biller only touches Biller Integration and configuration | good, but every change touches contracts between services |
| Money correctness | simple: one database transaction | simple: one database transaction for hold and ledger | hard: needs sagas for hold, capture and release |
| Effort for a team of 4 in 16 days | low | medium | very high (pipelines, deployment, tracing for each service) |

## Decision

We use option B: a **modular monolith**. The modules are Accounts and Wallet, Biller Catalog, Payment Processing,
Biller Integration, Fees and Commissions, Notifications, Fraud Checks and Reconciliation. Each module has its own
package, its own tests and a public `api` package. Notifications and Reconciliation become event consumers that
receive their input through a message broker (ADR 0004).

## Consequences

- The hold, the ledger entries and the audit record of one payment step are saved in one database transaction.
  No saga is needed for the money.
- The rule "modules only use the `api` package of other modules" is checked by `ModuleBoundaryTest` in every build.
- One deployable application is simple to build, test and roll back. The price is that all modules scale together.
  If one module needs its own scaling later, its event consumer can be moved to its own process without changing
  the other modules.
- A reviewer of this ADR should check the trade-off about scaling: we accept it for Phase 2.
