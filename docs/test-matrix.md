# Test matrix: the 8 hard cases

Each hard case in section 2.7 of the brief needs at least one automated test that is green in CI.
Status values: **written** (exists and passes), **partly** (a lower-level version exists), **planned**.

| # | Situation | Required outcome | Test (class) | Layer | Status | Needs |
|---|---|---|---|---|---|---|
| 1 | The app sends the same payment twice | One payment, one charge; the second request returns the first result | `HardCase1DuplicatePaymentTest` | Integration (API + PostgreSQL) | **written** | Payments: idempotency (FR-10) |
| 2 | ElectroCo takes 12 seconds | Payment becomes Unknown, the customer is told it is processing, the money stays held | `HardCase2BillerTimeoutTest` | Integration (API + PostgreSQL + MockBillerGateway) | **written** | Upgrade to real ElectroCo mock after merge |
| 3 | AquaCo refuses with an error code | Payment becomes Failed, the hold is released, the customer gets an SMS with a clear reason | `HardCase3BillerRefusalTest` | Integration (API + PostgreSQL) | **written** | Upgrade to real AquaCo adapter after merge |
| 4 | Two payments hit one wallet at once and it covers only one | One succeeds, one is Rejected, the balance never goes negative | `HardCase4ConcurrentWalletTest` | Integration (API + PostgreSQL locking) | **written** | Wallet + hold with locking (FR-12) |
| 5 | The SMS provider is down when a payment completes | The payment still completes; the SMS is retried 3 times and marked undelivered | `HardCase5SmsDownTest` and `HardCase5SmsDownEndToEndTest` | Unit + real `PaymentServiceImpl` | **written** | Done |
| 6 | TopUpNet calls the callback twice with "success" | The payment completes once; the second callback is ignored and logged | `HardCase6DuplicateCallbackTest` | Integration (API + PostgreSQL) | **written** | Upgrade to real TopUpNet mock after merge |
| 7 | The settlement file lists a payment PayLink has as Failed | The difference is flagged in the reconciliation report | `HardCase7ReconciliationTest` | Integration | planned | Reconciliation module (FR-26) |
| 8 | A new biller must be added | Only a new integration and configuration are added; other modules are unchanged | `HardCase8NewBillerTest` | Build check | planned | Biller adapter factory (FR-15) |

Related notification checks that already exist (all green in the local run, see `docs/testing.md`):

- FR-22: SMS and push on completed and failed payments (`NotificationServiceTest`).
- FR-23: 3 retries, then undelivered (`NotificationRetryTest`).
- A replayed payment event sends nothing new (`DuplicateEventTest`).

Put the hard case tests in `src/test/java/com/paylink/hardcases/`, one class per case, named as above,
so the TA can find them from this table.
