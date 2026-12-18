# PayLink | Phase 2 report

**Submission draft. Replace the evidence gaps on page 2 before exporting and uploading.**

## 1. System and architecture

PayLink is a Java 21 and Spring Boot modular monolith backed by PostgreSQL. Its six core modules cover accounts and wallet, biller catalog, payment processing, biller integration, fees and commissions, and notifications. Fraud checks and reconciliation are separate modules. The database is created by Flyway; the migrations define 28 tables. Running Compose starts the app, PostgreSQL and RabbitMQ. ElectroCo, AquaCo and TopUpNet run as in-app HTTP mocks. The live OpenAPI description is available under `/v3/api-docs`.

A customer gets an inquiry with the bill, fee and total. Payment reserves funds in a short database transaction, calls the biller outside that transaction, and either captures the hold, releases it on a refusal, or keeps it while the outcome is Unknown. On completion the ledger posts the customer debit, biller payable, fee income and agent commission, if any. A failed payment passes through Failed before funds are returned. A support-approved refund of a completed payment follows the team's separate refund decision (D-11).

ADRs 0001 to 0004 compare a modular monolith with alternatives, define module communication and table ownership, and explain the use of RabbitMQ. After commit, payment outcomes go through RabbitMQ to Notifications. Settlement-file events go through RabbitMQ to Reconciliation. The notification retry state is saved in PostgreSQL. This is a local demo, with mock providers; it is not safe to expose without authentication and authorization.

## 2. Pattern catalogue

- **State** (`payment/domain`): limits payment transitions. The final design keeps persisted status values independent from the objects that implement transitions.
- **Strategy** (`fees/domain`): chooses fixed, percentage, tiered or promotional fees without changing payment orchestration.
- **Chain of Responsibility** (`fraud/application`): lets fraud checks reject in a predictable order and report a reason.
- **Adapter and Factory** (`biller`): maps biller-specific protocols and amounts into a common interface and selects the adapter by biller code.
- **Observer** (`notifications`): sends SMS and push from a committed payment event without coupling payment logic to providers. The team rejected shared failure handling that would have let SMS failure suppress push.

`docs/patterns/README.md` maps patterns to code and links the before/after code, prompts, answers and critiques.

## 3. Quality and deployment

Performance is bounded by biller response time and request concurrency; a timeout doesn't release the hold early. Wallet locking covers one wallet, not every payer. Availability is limited by the single local app/database and the broker; there is no outbox guaranteeing recovery of a publish lost before RabbitMQ accepts it. Modifiability depends on module boundaries and individual adapters. Estimates and targets are not measured results; see `docs/quality-analysis.md`.

CI lints and builds with Maven, runs tests, reports JaCoCo coverage, builds images and starts Compose for health/API/database/broker checks. A main-branch job targets the team's labeled self-hosted runner. `scripts/rollback.sh` selects the previous app image; it does not reverse database migrations.

Local Compose adds no cloud bill but relies on the laptop. A VM adds recurring compute and maintenance costs and can scale vertically; a single VM is still a failure point. Managed containers add runtime and managed database/broker costs but support rolling releases and independent scaling, at higher operational complexity. The full trade-offs are in `docs/deployment-comparison.md`.

=== PAGE BREAK ===

## 4. Test and pipeline evidence

**Fill from the exact submission commit.** No runtime results are asserted in this draft.

- Final commit SHA and Actions run URL: [add the real SHA and link]
- Surefire counts (run/passed/failed/skipped): [add actual totals]
- Domain line coverage, target above 70%: [add actual percentage and link]
- Compose smoke (API operation count, three billers, PostgreSQL, RabbitMQ): [add actual CI result]
- Main deploy and health check: [add run and outcome]
- NFR table (correctness, performance, resilience, modifiability, auditability, testability): [add measured values or mark unmeasured]
- Three TDD cycles: [add each feature and its red, green and refactor commit SHAs]

`docs/test-matrix.md` names the eight hard-case tests and where their evidence stops. In particular, distinguish PostgreSQL from in-memory tests, and a notification unit test from live broker delivery.

## 5. ElectroCo v2 change request

The adapter and mock use `meter` and `billRef`, integer piasters, and signed HTTP requests. The project lists the following nine changed paths for the original v2 work. Confirm this list against the actual v2 pull request and link it to prove no other modules changed.

- `src/main/java/com/paylink/biller/application/ElectroCoAdapter.java`
- `src/main/java/com/paylink/biller/mock/ElectroCoMockController.java`
- `src/main/java/com/paylink/biller/BillerConfiguration.java`
- `src/main/resources/application.yml`
- `docs/design/biller-mock-contract.md`
- `docs/design/electroco-v2-change.md`
- `src/test/java/com/paylink/biller/ElectroCoV2Test.java`
- `src/test/java/com/paylink/biller/MockBillerServer.java`
- `src/test/java/com/paylink/biller/BillerMockContractTest.java`

## 6. Using AI

The shared prompt log records corrections around wallet reads, test setup for verification limits, timestamps in schema diagrams, broker startup, notification failure isolation, and CI image/build failures. AI helped draft tests and identify mismatches; the team checked those suggestions against the requirements and code. It was wrong when it assumed a basic account could pass a higher single-payment test despite its lower daily limit, and when retrying a Docker image pull did not fix rate limits.

The prompt log has 11 Phase 2 entries dated 14 to 17 December. Ten entries record a rejected or fixed suggestion, including one partial rejection; one entry records an accepted result. Team roles: [name who led requirements/product, quality/DevOps and architecture].

Demo video link: [add the eight-minute video from the final build].
