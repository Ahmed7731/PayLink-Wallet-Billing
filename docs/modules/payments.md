# Payments, fees and the biller catalog: how to use them

This page is for the modules that call Payment Processing (Notifications, Reconciliation, Biller Integration) and
for the demo. The public interfaces are in `com.paylink.payment.api`, `com.paylink.fees.api` and
`com.paylink.billercatalog.api`.

## What belongs to which module (ADR 0003)

| Module | Package | Tables it writes |
|---|---|---|
| Payment Processing | `com.paylink.payment` | `bill_inquiry`, `payment`, `payment_transition`, `idempotency_record`, `refund_request` |
| Fees and Commissions | `com.paylink.fees` | `fee_rule`, `promotion`, `commission` |
| Biller Catalog | `com.paylink.billercatalog` | `biller`, `biller_service`, `biller_service_field` |

Payment Processing never writes a wallet or a ledger row itself: it calls `WalletService`, and it never prices a
bill itself: it calls `FeeService`. `ModuleBoundaryTest` fails the build if any of the three packages imports the
inside of another module.

## The flow of one payment (section 2.2 of the brief)

```java
// 1. the customer asks what the bill costs. No money moves.
InquiryView inquiry = payments.inquire(new InquiryCommand(accountId, billerServiceId,
        Map.of("meterNumber", "12345678"), Money.ZERO, "sara"));

// 2. the customer confirms, with a key that identifies this attempt (FR-10).
PaymentView paid = payments.pay(new InitiatePaymentCommand(accountId, null,
        inquiry.inquiryReference(), "2f8c1d40-...", "sara"));
```

Inside `pay`:

1. the inquiry is read and the bill is asked again at the biller, so a changed bill is refused with `QUOTE_CHANGED`
   (FR-9 scenario 3);
2. the fee is quoted again from the current rules, and a changed fee is refused the same way;
3. the payment row is saved as `INITIATED` with its idempotency key in one transaction, so two requests that arrive
   together cannot both create a payment (FR-10);
4. the fraud checks and the hold run in one locked step inside `WalletService.runLocked`: the available balance is
   read inside the lock and compared with the total before `reserve` is called, so a wallet that is too small is
   rejected without an exception leaving the lock (FR-12, FR-18). The `catch` of `InsufficientFundsException` stays
   as a second guard, but it must not be the normal path: Spring marks a transaction rollback only once an inner
   transaction of it has failed, and the commit of the locked step would then fail with
   `UnexpectedRollbackException`. This was found by running the flow against a real PostgreSQL 14, not by the unit
   tests on in-memory storage;
5. the payment becomes `SENT_TO_BILLER`, and only then is the biller called, outside any database transaction;
6. the answer is applied: `COMPLETED` with the capture, the fee income and the agent commission, or `FAILED` and
   then `REFUNDED` with the hold released, or `UNKNOWN` with the money still held (FR-12, FR-13);
7. the event of step 6 is published after the transaction of that step has been committed (ADR 0002).

## The eight states (FR-11, section 2.5)

| From | May become |
|---|---|
| `INITIATED` | `FUNDS_HELD`, `REJECTED` |
| `FUNDS_HELD` | `SENT_TO_BILLER` |
| `SENT_TO_BILLER` | `COMPLETED`, `FAILED`, `UNKNOWN` |
| `UNKNOWN` | `COMPLETED`, `FAILED` |
| `FAILED` | `REFUNDED` |
| `COMPLETED`, `REJECTED`, `REFUNDED` | nothing, they are final |

Any other move answers `409 INVALID_PAYMENT_TRANSITION` and changes nothing. The rule is the State pattern in
`com.paylink.payment.domain`; see `docs/patterns/state-payment.md`. Every accepted move writes one row of
`payment_transition`, which `GET /api/payments/{id}/transitions` returns.

An `UNKNOWN` payment keeps its hold. Nothing releases it automatically: a callback, a status query or reconciliation
has to say that the biller did not receive the money (FR-13).

## Fees (FR-16, section 2.6)

| Service type | Rule | Values |
|---|---|---|
| Electricity, water | fixed | `fee.fixed.amount` = 2.50 |
| Mobile top-up | percentage with a minimum | `fee.percent.rate` = 0.0150, `fee.percent.min` = 1.00 |
| Internet | tiered | `fee.tier.threshold` = 200.00, `fee.tier.low` = 2.00, `fee.tier.high` = 4.00 |
| Any biller with an active `promotion` row | zero | the fee is 0.00 |

A row in `fee_rule` for the service wins over the default of its service type. The percentage is rounded half up to
two decimals first and the minimum is applied after that (decision D-06). Promotion dates are days in Africa/Cairo
and both the start and the end date are included (decision A-18).

The agent commission is `commission.rate` (0.40) of the fee that was charged, never of the bill, and it is written
once per payment by the unique row in `commission` (FR-17).

## The mock billers

`MockBillerGateway` stands in for the three billers until the Biller Integration module provides the adapters. It
implements `com.paylink.payment.application.BillerGateway`, which is the seam: the real adapters implement the same
interface and the payment module does not change (FR-15, NFR-4).

| What the customer types | What the mock does |
|---|---|
| a value of exactly `00000000` | the inquiry finds nothing, `422 BILLER_INQUIRY_FAILED` |
| a value that ends with `8` | the biller never answers, the payment becomes `UNKNOWN` |
| a value that ends with `9` | the biller refuses, the payment becomes `FAILED` and `REFUNDED` |
| anything else | the payment is confirmed at once |

The bill is 350.00 for electricity, 120.00 for water and 250.00 for internet. A mobile top-up has no bill at the
biller: the amount the customer typed is the bill (decision A-16).

## REST endpoints

The OpenAPI description is generated by springdoc from the annotations on the controllers, like the accounts
module: start the application and read `/v3/api-docs`, or open `/swagger-ui.html`. Every controller has a `@Tag`,
every endpoint an `@Operation` summary, and the request and response bodies are records in the controller or in the
`api` package.

The header `X-Actor` names who made the call and is written to the audit log. The header `X-Role` is only used by
the admin endpoints; see the note at the end of this page.

| Method and path | Purpose | Needs |
|---|---|---|
| `GET /api/billers` | the active billers with their services and fields (FR-7) | |
| `GET /api/billers/{billerId}` | one biller | |
| `GET /api/biller-services/{id}` | one service: fields, minimum and maximum amount | |
| `POST /api/admin/billers` | add a biller (FR-6) | `X-Role: ADMIN` |
| `PUT /api/admin/billers/{id}` | change the name or the protocol | `X-Role: ADMIN` |
| `POST /api/admin/billers/{id}/enable`, `.../disable` | enable or disable a biller | `X-Role: ADMIN` |
| `POST /api/admin/billers/{id}/services` | add a service with its fields and range | `X-Role: ADMIN` |
| `PUT /api/admin/biller-services/{id}` | change the name or the range of a service | `X-Role: ADMIN` |
| `POST /api/admin/biller-services/{id}/enable`, `.../disable` | enable or disable a service | `X-Role: ADMIN` |
| `GET /api/admin/billers`, `GET /api/admin/biller-services` | the whole catalog, including the disabled entries | |
| `POST /api/fee-quotes` | the fee of one amount, read from the current configuration (FR-16, NFR-7) | |
| `POST /api/inquiries` | ask a biller what a bill costs (FR-8) | |
| `GET /api/inquiries/{reference}` | one inquiry | |
| `POST /api/payments` | pay the inquiry (FR-9, FR-10) | `X-Idempotency-Key` |
| `GET /api/payments/{id}` | one payment and its state | |
| `GET /api/payments?reference=...` or `?accountId=...` | a payment by reference, or the payments of one account | |
| `GET /api/payments/{id}/transitions` | every state change, oldest first | |
| `POST /api/payments/{id}/status-queries` | ask the biller again about an `UNKNOWN` payment (FR-13) | |
| `POST /api/payments/callbacks` | a late biller answer, for example from TopUpNet (FR-14) | |
| `POST /api/payments/{id}/refund-requests` | a customer asks for the money of a completed payment back (FR-27) | |
| `GET /api/refund-requests?status=PENDING` | the refund requests for support | |
| `POST /api/refund-requests/{id}/approve`, `.../decline` | support decides (FR-27) | |

Errors use the shape of `ApiExceptionHandler`: `{"error": "INVALID_PAYMENT_TRANSITION", "message": "..."}` with the
status of the error. The codes of this module are `INVALID_PAYMENT_TRANSITION`, `INSUFFICIENT_FUNDS`,
`IDEMPOTENCY_KEY_REQUIRED`, `IDEMPOTENCY_KEY_TOO_LONG`, `IDEMPOTENCY_KEY_CONFLICT`, `INQUIRY_NOT_FOUND`,
`INQUIRY_EXPIRED`, `INQUIRY_NOT_YOURS`, `QUOTE_CHANGED`, `BILLER_INQUIRY_FAILED`, `AMOUNT_OUT_OF_RANGE`,
`SERVICE_NOT_AVAILABLE`, `PAYMENT_NOT_UNKNOWN`, `CALLBACK_NOT_MATCHED`, `INVALID_OUTCOME`, `REFUND_NOT_ALLOWED`,
`REFUND_ALREADY_REQUESTED`, `REFUND_ALREADY_DECIDED` and, for the catalog, `FIELD_REQUIRED`, `FIELD_FORMAT`,
`FIELD_UNKNOWN`, `BILLER_CODE_EXISTS`, `INVALID_RANGE`.

## What was verified and what was not

- `mvn verify` passes on Java 21 with Maven 3.9.9: 162 tests, 0 failures, 0 Checkstyle violations, and 73.7% line
  coverage (the domain packages are between 88% and 93%).
- The Spring context, the migrations V1 to V7 and every statement of the three JDBC stores were run against a real
  PostgreSQL 14 with an embedded server, on three flows: a completed payment with the idempotency replay and an
  approved refund, a rejected payment and an `UNKNOWN` payment completed by a callback, and a refused payment with
  an agent commission. The rows of `payment`, `payment_transition`, `bill_inquiry`, `idempotency_record`,
  `hold`, `commission` and `audit_log` were checked with SQL after each flow. That test needs a database, so it is
  not committed: the pipeline has no database, and a test that needs one would fail there.
- The concurrency of two payments on one wallet is tested on the in-memory stores, which lock the wallet in Java.
  The database lock (`SELECT ... FOR UPDATE`) itself was not exercised under load.

## What is not done here

- **The real biller adapters.** They belong to the Biller Integration module (Mark Emad). They implement
  `BillerGateway`; the mock is replaced, not edited.
- **The 1, 5 and 15 minute status queries.** The retry timer and its attempt count live in the table
  `status_query_retry`, which belongs to Biller Integration. This module offers the single call
  (`queryStatus`, `POST /api/payments/{id}/status-queries`).
- **The storage of callback event ids.** The table `biller_callback_event` belongs to Biller Integration. The
  duplicate protection of this module is the state of the payment and the idempotent capture and commission, so a
  repeated callback moves no money and writes an audit record `CALLBACK_IGNORED`.
- **Authentication and roles.** The requirements leave the authentication mechanism open (section 3.2). The admin
  endpoints read the header `X-Role` and refuse anything but `ADMIN` with `403 FORBIDDEN`, so FR-6 scenario 4 is
  visible in the API, but the header is a placeholder for the real staff login.
- **The seed rows of the catalog.** The migrations belong to the schema owner (ADR 0003), so this module does not add
  a migration that inserts ElectroCo, AquaCo and TopUpNet. Fill the catalog once through the admin endpoints before
  the demo:

```bash
# ElectroCo with an electricity service and a meter number field
curl -X POST localhost:8080/api/admin/billers -H 'Content-Type: application/json' \
  -H 'X-Actor: admin' -H 'X-Role: ADMIN' \
  -d '{"code":"ELECTROCO","name":"ElectroCo","protocolType":"REST_JSON"}'

curl -X POST localhost:8080/api/admin/billers/1/services -H 'Content-Type: application/json' \
  -H 'X-Actor: admin' -H 'X-Role: ADMIN' \
  -d '{"name":"Electricity","serviceType":"ELECTRICITY","minAmount":5.00,"maxAmount":10000.00,
       "fields":[{"fieldName":"meterNumber","label":"Meter number","format":"^[0-9]{8}$","required":true}]}'
```

The fee of the service comes from `config_setting` until the admin adds a `fee_rule` row for it.
