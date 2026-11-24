# User Stories FR-19 to FR-28

## FR-19: Velocity block

**Priority:** Should

**Story:** As the system owner, I want an account that makes more than 5 payments in 60 seconds to be blocked for 10 minutes, so that stolen or scripted accounts cannot drain a wallet quickly.

**Acceptance criteria**

1. **Given** an account has started 5 payments in the last 60 seconds, **when** it starts a 6th payment, **then** the payment is `Rejected`, no money is held, the reason says "too many payments", and the account is blocked for 10 minutes.
2. **Given** an account is blocked by the velocity rule, **when** it starts any payment during the 10 minutes, **then** the payment is `Rejected` with the reason "account temporarily blocked".
3. **Given** the 10 minutes have passed, **when** the account starts a payment, **then** the velocity block no longer applies and the payment can move to `FundsHeld` if the other checks pass.

**Notes:** The numbers 5, 60 seconds and 10 minutes are read from configuration. The check runs before money is held (section 2.2, step 4).

---

## FR-20: Support searches a payment

**Priority:** Must

**Story:** As a support employee, I want to search a payment by its reference and see its full history, so that I can explain to a customer what happened to their money.

**Acceptance criteria**

1. **Given** a payment exists, **when** support searches by its reference, **then** the system shows that payment with its biller, amount, fee, total and current state.
2. **Given** the payment has changed state several times, **when** support opens it, **then** the system lists every state change in order with its time (for example Initiated, FundsHeld, SentToBiller, Unknown, Completed) and every ledger entry linked to the payment (hold, charge, release, refund).
3. **Given** no payment has that reference, **when** support searches for it, **then** the system shows "payment not found" and no data.

**Notes:** The search is read-only and changes no balance.

---

## FR-21: Support blocks and unblocks an account

**Priority:** Should

**Story:** As a support employee, I want to block and unblock an account, so that I can stop a suspected fraud case and restore the customer once it is checked.

**Acceptance criteria**

1. **Given** an active account, **when** support blocks it and gives a reason, **then** the account is marked blocked and any new payment from it is `Rejected` with the reason "account blocked".
2. **Given** a blocked account, **when** support unblocks it, **then** the account is active again and its next payment passes the blocked-account check.
3. **Given** support blocks or unblocks an account, **when** the action is saved, **then** an audit record stores who did it, when, and why. The action creates no ledger entry, so the balance does not change.

**Notes:** The blocked-account check is part of the fraud checks in section 2.2, step 4.

---

## FR-22: SMS and push on completion and failure

**Priority:** Must

**Story:** As a customer, I want an SMS and a push message when my payment completes or fails, so that I know the result without opening the app.

**Acceptance criteria**

1. **Given** a payment becomes `Completed`, **when** the state change is saved, **then** the customer receives an SMS and a push message showing the amount and the total.
2. **Given** a payment becomes `Failed`, **when** the state change is saved, **then** the customer receives an SMS and a push message that give a clear reason (for example the biller's refusal).
3. **Given** the SMS provider is down, **when** a payment completes, **then** the payment stays `Completed`, the money is not affected, and the unsent message is handled by FR-23.

**Notes:** No final message is sent while a payment is `Unknown`, because the result is not known yet.

---

## FR-23: Failed notifications are retried

**Priority:** Should

**Story:** As a customer, I want a failed notification to be sent again, so that a short outage does not make me miss the result of my payment.

**Acceptance criteria**

1. **Given** a notification fails to send, **when** the system handles the failure, **then** it retries the same message up to 3 times.
2. **Given** a retry works, **when** the message is delivered, **then** it is marked delivered and no more retries are made.
3. **Given** all 3 retries fail, **when** the last retry ends, **then** the message is marked `undelivered`, the failure is logged, and the payment state does not change.

**Notes:** The retry count (3) is read from configuration.

---

## FR-24: Admin edits fees and limits without redeploying

**Priority:** Should

**Story:** As an admin, I want to edit fee and limit values without redeploying the system, so that I can follow business changes (for example a promotion) quickly and safely.

**Acceptance criteria**

1. **Given** an admin is logged in, **when** they change an editable value (see A-31), **then** the new value is saved as an exact decimal or date and is used by the next payment, with no restart or redeploy.
2. **Given** a change is not allowed (a negative or non-numeric value, a minimum above a maximum, an end date before a start date, or a user who is not an admin), **when** it is saved, **then** it is refused with a clear message and the old value stays.
3. **Given** a change is saved, **when** it succeeds, **then** an audit record stores who changed it, the old value, the new value, and when.

**Notes:** Editable values stay in section 2.6 form: amounts in EGP, percentages, tiers and dates.

---

## FR-25: Audit log

**Priority:** Must

**Story:** As a PayLink auditor, I want every money movement and every admin action written to an audit log, so that we can always show who did what, when and why.

**Acceptance criteria**

1. **Given** a money movement happens (top-up, hold, charge, release, refund, fee income or commission), **when** it is saved, **then** an audit record stores who caused it, when, why, the exact amount, and the payment reference if there is one. A movement is never saved without its audit record.
2. **Given** an admin or support employee changes something (for example a biller, a fee or limit value, an account block, or a refund approval), **when** the change is saved, **then** an audit record stores who did it, when, what changed (old value and new value) and why.
3. **Given** an audit record exists, **when** anyone tries to edit or delete it, **then** the system refuses and the record stays unchanged.

**Notes:** When the system acts by itself (for example a timeout or a callback from a biller), "who" is "system" and "why" names the event. The audit log never replaces the ledger: balances are still computed from ledger entries.

---

## FR-26: Daily reconciliation report

**Priority:** Should

**Story:** As a support employee, I want a daily report that compares PayLink's payments with the biller's settlement file, so that I can find money that does not match.

**Acceptance criteria**

1. **Given** a biller's settlement file for a day, **when** the daily reconciliation runs, **then** the system compares every line with PayLink's payments to that biller for the same day and produces a report that shows how many payments matched and lists every difference.
2. **Given** a difference is found (the file lists a payment PayLink does not have, PayLink shows `Completed` but the file does not list it, the amounts differ, or the file lists a payment PayLink has as `Failed`), **when** the report is made, **then** each one is flagged with the payment reference, PayLink's amount, the biller's amount and the kind of difference, for support to review. No money moves automatically.
3. **Given** a payment is `Unknown`, **when** the file lists it as paid, **then** it becomes `Completed`; **when** the file does not list it, **then** it becomes `Failed` and the hold is released back to the wallet (`Refunded`).

**Notes:** Amounts in the report are exact decimals. A payment in `Unknown` is never refunded before reconciliation or a biller answer says the biller did not receive it (section 2.5).

---

## FR-27: Refund of a completed payment

**Priority:** Could

**Story:** As a customer, I want to ask for a refund of a completed payment and have support approve it, so that I get my money back when a payment was a mistake.

**Acceptance criteria**

1. **Given** a payment is `Completed` and has no pending or approved refund, **when** its customer asks for a refund and gives a reason, **then** a refund request is saved as pending, the payment stays `Completed`, and no money moves yet. A request for any other payment is refused with a clear reason.
2. **Given** a pending refund request, **when** support approves it, **then** one refund ledger entry credits the wallet with the exact total paid (the amount plus the fee, see A-25), so the balance (the sum of ledger entries) goes up by that amount, and the request is marked approved.
3. **Given** a pending refund request, **when** support declines it with a reason, **then** no money moves and the request is marked declined.

**Notes:** Approving or declining is an audit record (FR-25). A payment can be refunded only once.

---

## FR-28: Daily totals for admin

**Priority:** Could

**Story:** As an admin, I want to see the daily totals of payments, fees earned, commissions paid and failures per biller, so that I can follow how the business is doing each day.

**Acceptance criteria**

1. **Given** a day, **when** an admin opens the daily totals, **then** the system shows for that day the number and total amount of completed payments, the total fees earned, the total commissions paid, and the number of failed payments for each biller.
2. **Given** the totals are shown, **when** they are calculated, **then** the amounts come from ledger entries and payment records, so they match the ledger, and a day with no activity shows zeros instead of an error.
3. **Given** a user who is not an admin, **when** they ask for the daily totals, **then** the system refuses.

**Notes:** All amounts are exact decimals in EGP.
