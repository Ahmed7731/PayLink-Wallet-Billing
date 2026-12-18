# Automated tests for the eight hard cases

These are implementation pointers, not pass results. Record status from the exact submission commit.

| # | Actual test | What it checks and what remains |
|---|---|---|
| 1 | `PaymentIdempotencyTest`; `scripts/smoke.py` | In-memory test asserts the first payment is returned without a second charge. The smoke test replays over HTTP and checks the PostgreSQL wallet balance. |
| 2 | `HardCase2TimeoutIntegrationTest` | HTTP mock delays 12 seconds, payment becomes Unknown and the hold remains. `PaymentView` exposes a customer-facing `statusMessage`; read it on the live API. |
| 3 | `HardCase3AquaRefusalIntegrationTest`; `scripts/smoke.py` | Unit/integration test asserts Failed then Refunded and funds released. Compose test adds the broker-delivered SMS reason. |
| 4 | `HardCase4ConcurrentPaymentsTest`; `HardCase4ConcurrentReservationsTest`; `scripts/smoke.py` | The Java tests use in-memory stores. Compose exercises simultaneous API calls against PostgreSQL and checks one Completed, one Rejected and no negative balance. |
| 5 | `HardCase5SmsDownTest` | Observer test fakes a completed payment. It asserts push succeeds and SMS is attempted four times (first attempt plus three retries), ending Undelivered. Check retry persistence separately on the stack. |
| 6 | `HardCase6DuplicateCallbackIntegrationTest` | First callback completes the payment; second is ignored and logged, using test storage. The Compose test adds one live TopUpNet callback. |
| 7 | `ReconciliationHardCase7Test`; `scripts/smoke.py` | Tests flag a settlement contradicting a failed payment. Compose checks a real RabbitMQ consumer produces a settlement report without manual processing. |
| 8 | `HardCase8NewBillerTest` | Exercises a new test adapter and catalog config. In the report, link the actual integration-only change diff as supporting evidence. |
