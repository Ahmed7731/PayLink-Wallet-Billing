# Accounts and Wallet, and Fraud Checks: how to use them

This page is for the modules that call them (Payment Processing, Fees, Notifications, Reconciliation).
The public interfaces are in `com.paylink.accounts.api` and `com.paylink.fraud.api`.

## Wallet rules

- A balance is never stored. `getBalance` adds up the ledger entries of the wallet, in two buckets:
  `AVAILABLE` (can be spent) and `HELD` (reserved for a payment).
- Ledger entry types (decision A-09): `TOPUP`, `HOLD`, `RELEASE`, `CHARGE`, `FEE_INCOME`, `COMMISSION`, `REFUND`.
  `HOLD` moves money from available to held (two rows), `RELEASE` moves it back (two rows), `CHARGE` removes it
  from held (one row).
- Every ledger entry is saved together with an audit record in the same transaction.
- `reserve`, `capture` and `release` are safe to call twice for the same payment.
- `reserve` throws `InsufficientFundsException` (409, `INSUFFICIENT_FUNDS`) when the available balance is lower
  than the amount, so a balance can never become negative.
- The payment row must exist before `reserve`, because `hold.payment_id` and `ledger_entry.payment_id` are foreign
  keys to `payment`.

## Calling order for one payment (section 2.2 of the brief)

```java
// 1. The payment row exists with status INITIATED. billAmount is the bill without the fee, total includes the fee.
// 2. Fraud check and hold in one locked step, so two payments of one customer cannot both pass the daily limit.
HoldView hold = wallets.runLocked(walletId, () -> {
    FraudResult fraudResult = fraud.check(new FraudContext(accountId, billAmount, paymentId));
    if (!fraudResult.passed()) {
        return null;                                   // save the payment as REJECTED with fraudResult.reason()
    }
    return wallets.reserve(walletId, paymentId, totalAmount, "payment-service");
});
// InsufficientFundsException: save the payment as REJECTED and keep the exception message as the reason.
// Do not let the exception escape from runLocked: the velocity rule writes a block, and an exception would roll it back.

// 3. Commit, then call the biller. Never keep a database transaction open while waiting for a biller.
// 4. Biller confirms:  wallets.capture(paymentId, actor);
//                      wallets.credit(WalletService.FEE_INCOME_WALLET_ID, feeMinusCommission, EntryType.FEE_INCOME, paymentId, "Service fee", actor);
//                      agent payment: wallets.credit(agentWalletId, commission, EntryType.COMMISSION, paymentId, "Agent commission", actor);
// 5. Biller refuses:   wallets.release(paymentId, actor, "reason for the customer");  then the payment is REFUNDED.
// 6. Unknown:          do nothing to the wallet. The hold stays until the payment is Completed or Failed.
```

## Fraud rules (chain of responsibility)

Order: blocked account, single-payment limits, daily limit, velocity. The first rule that rejects stops the chain.

| Rule | Rejects with code | When |
|---|---|---|
| Blocked account | `ACCOUNT_BLOCKED` | the account has a block that has not ended |
| Single limit | `AMOUNT_TOO_LOW`, `AMOUNT_TOO_HIGH` | bill amount below 5.00 or above 10,000.00 EGP |
| Daily limit | `DAILY_LIMIT_EXCEEDED` | bill amounts of today (Cairo day) plus this payment above 5,000 (BASIC) or 30,000 (VERIFIED). Payments in FUNDS_HELD, SENT_TO_BILLER, UNKNOWN and COMPLETED count. |
| Velocity | `VELOCITY_LIMIT` | 5 payments or more started in the last 60 seconds, so this is the 6th. The account is blocked for 10 minutes. |

All numbers come from `config_setting` (keys `limit.*` and `velocity.*`).

## Testing without a database

`com.paylink.support.WalletFixture` (in `src/test`) gives a real `WalletService` on in-memory storage, with
`walletWithBalance("400.00")`. `InMemoryAccountStore`, `InMemoryPaymentActivity`, `InMemoryAuditRecorder`,
`FakeConfigProvider` and `MutableClock` are available in the same way.

## REST endpoints of these modules

| Method and path | Purpose |
|---|---|
| `POST /api/accounts/customers`, `POST /api/accounts/agents` | register (FR-1) |
| `GET /api/accounts/{accountId}` | account, wallet id, blocked flag |
| `POST /api/accounts/{accountId}/verification-requests` | customer asks to become verified |
| `GET /api/verification-requests?status=PENDING` | admin lists requests |
| `POST /api/verification-requests/{id}/approve`, `.../reject` | admin decides (FR-2) |
| `POST /api/accounts/{accountId}/block`, `.../unblock`, `GET .../blocks` | support (FR-21) |
| `GET /api/wallets/{walletId}/balance`, `GET .../transactions` | balance and history (FR-3) |
| `POST /api/wallets/{walletId}/top-ups` | card or agent cash top-up (FR-4) |

The header `X-Actor` names who made the call and is written to the audit log. The documentation is generated
at `/v3/api-docs` and `/swagger-ui.html` once the springdoc dependency is in the `pom.xml`.
The simulated card gateway accepts every card number of 13 to 19 digits except numbers that end with `0002`.
