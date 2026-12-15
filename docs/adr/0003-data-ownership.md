# ADR 0003: Who owns which data

- Status: accepted
- Date: 2026-12

## Context

All modules use one PostgreSQL database with 27 tables (`docs/design/er.puml`). A balance must never be wrong,
and a module must be replaceable without breaking the others.

## Options

| | A. One shared schema, any module reads and writes any table | B. Each table has one owner module, others use its `api` | C. One database per module |
|---|---|---|---|
| Speed to build | fastest | fast | slow (several databases in compose, no joins) |
| Risk of wrong data | high: two modules can change a ledger | low: only the owner writes | low |
| Money in one transaction | yes | yes | no, needs sagas |
| Modifiability | weak | good | good |

## Decision

Option B. A table is written only by its owner module. Other modules use the owner's `api` interface.

| Owner module | Tables |
|---|---|
| Accounts and Wallet | `staff_user`, `account`, `wallet`, `verification_request`, `account_block`, `ledger_entry`, `hold` |
| Biller Catalog | `biller`, `biller_service`, `biller_service_field` |
| Fees and Commissions | `fee_rule`, `promotion`, `commission` |
| Payment Processing | `bill_inquiry`, `payment`, `payment_transition`, `idempotency_record`, `refund_request` |
| Biller Integration | `biller_callback_event`, `status_query_retry` |
| Notifications | `notification_template`, `notification` |
| Reconciliation | `settlement_file`, `settlement_record`, `reconciliation_difference` |
| Shared (written through an interface by every module) | `audit_log` (`AuditRecorder`), `config_setting` (`ConfigProvider`, edited by an admin) |

Exceptions, all read-only and written down here:

- Foreign keys: `ledger_entry.payment_id` and `hold.payment_id` point to `payment`. This is a reference, not a write.
- Fraud Checks reads the table `payment` (daily total and number of payments in the last minute) with its own
  read-only queries in `JdbcPaymentActivity`. The alternative was a method on the payment module for each query.
  We chose the direct read because the two queries are simple and the index `idx_payment_account_created` was
  made for them. If the payment table changes, this class changes with it.

## Consequences

- The ledger can only be changed by `WalletService`, so the balance rules are in one place.
- The migrations are in order of the foreign keys (V2 accounts, V3 catalog and fees, V4 payments,
  V5 ledger and commission, V6 integration, notifications and reconciliation, V7 audit and configuration).
  A new table goes into a new migration file, and the owner module writes it.
- Timestamps are `TIMESTAMPTZ`, so the velocity rule and the daily limit do not depend on the server time zone.
