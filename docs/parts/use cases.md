# PayLink System Use Cases (FR-1 to FR-28)

This document defines the 28 functional use cases for the **PayLink** backend system, derived from the PayLink Student Brief (Sections 2.3, 2.5, 2.6, 3.1, and 3.4) and user stories (FR-1 to FR-28).

* **Money & Ledger Rule:** All monetary amounts use exact decimal types (in EGP) and never floating-point numbers. Wallet balances (`available` and `held`) are never overwritten directly; they are always computed by summing immutable ledger entries.
* **Payment Life Cycle States:** Every payment exists in exactly one state: `Initiated`, `FundsHeld`, `Rejected`, `SentToBiller`, `Completed`, `Failed`, `Unknown`, or `Refunded`. (`Completed`, `Rejected`, and `Refunded` are final states; a payment in `Unknown` is never refunded automatically).
* **System Modules:** Accounts and Wallet, Biller Catalog, Payment Processing, Biller Integration, Fees and Commissions, Notifications, Fraud Checks, and Reconciliation.

---

## Module 1: Accounts and Wallet (UC-01 to UC-05)

### UC-01: Register Customer Account (FR-1)
* **Primary Actor:** New Customer
* **Module:** Accounts and Wallet
* **Preconditions:** The customer does not have an existing account with the provided phone number.
* **Main Success Scenario:**
  1. Customer submits registration details (name, unique phone number, and password).
  2. System validates that all required fields are present and the phone number is not already registered.
  3. System creates a new customer account with verification level set to `Basic` (configured daily payment limit: `5,000.00` EGP).
  4. System initializes a wallet for the customer with `0.00` EGP available balance and `0.00` EGP held balance.
  5. System confirms successful registration.
* **Alternative / Exception Flows:**
  * *2a. Duplicate Phone Number:* System rejects the request with reason `"phone number already registered"` and creates no account.
  * *2b. Missing Information:* System rejects the request, naming the missing field, and creates no account or wallet.

### UC-02: Upgrade Customer Verification Level (FR-2)
* **Primary Actor:** Admin (Secondary: Basic Customer)
* **Module:** Accounts and Wallet
* **Preconditions:** Customer has a `Basic` account and has submitted a simulated verification request.
* **Main Success Scenario:**
  1. Admin reviews and approves the customer's verification request.
  2. System updates the customer's verification level from `Basic` to `Verified`.
  3. System applies the configured `Verified` daily payment limit (`30,000.00` EGP) immediately to subsequent payments.
  4. System records the approval in the audit log (admin ID, timestamp, old level, new level).
* **Alternative / Exception Flows:**
  * *1a. Request Not Approved:* Customer remains `Basic` and the `5,000.00` EGP daily limit continues to apply.

### UC-03: View Wallet Balance and Transaction History (FR-3)
* **Primary Actor:** Customer
* **Module:** Accounts and Wallet
* **Preconditions:** Customer is authenticated.
* **Main Success Scenario:**
  1. Customer requests to view their wallet details.
  2. System computes the customer's `available` balance and `held` balance by summing their ledger entries.
  3. System retrieves the customer's paginated ledger entries sorted newest first (showing date, entry type, exact decimal amount, and reference).
  4. System displays the balances and transaction history.
* **Alternative / Exception Flows:**
  * *3a. No Transactions Yet:* System displays `0.00` EGP available, `0.00` EGP held, and an empty history list.
  * *1a. Unauthorized Access:* If a customer requests another customer's wallet or history, the system refuses access.

### UC-04: Top Up Wallet (FR-4)
* **Primary Actor:** Customer or Agent
* **Module:** Accounts and Wallet
* **Preconditions:** Customer wallet exists; top-up amount is strictly greater than `0.00` EGP.
* **Main Success Scenario (Simulated Card Top-Up):**
  1. Customer enters a positive top-up amount and simulated card details.
  2. System sends the request to the simulated card gateway, which approves it.
  3. System records a `TOPUP` ledger entry (`+amount` in exact decimals) and an audit record.
  4. System returns the updated available balance computed from the ledger.
* **Alternative / Exception Flows:**
  * *1a. Agent Cash Top-Up:* Customer hands cash to an agent; the agent submits the top-up for the customer's wallet. System records a `TOPUP` ledger entry noting the agent's ID and writes an audit record.
  * *1b. Invalid Amount ($\le 0.00$ EGP):* System rejects the request with `"invalid amount"` and creates no ledger entry.
  * *2a. Card Declined:* Simulated gateway declines the card; system displays the decline reason and creates no ledger entry.

### UC-05: Record Ledger Entries and Compute Balances (FR-5)
* **Primary Actor:** System (Internal Operation)
* **Module:** Accounts and Wallet
* **Preconditions:** A financial operation (top-up, hold, charge, release, refund, fee income, or commission) is triggered.
* **Main Success Scenario:**
  1. System opens a single atomic database transaction for the money movement.
  2. System writes immutable ledger entries using exact decimal types (never overwriting a stored balance column directly).
  3. System writes the corresponding audit log entry in the same transaction.
  4. System commits the transaction; all balance queries compute `available` and `held` balances as the sum of these ledger entries.
* **Alternative / Exception Flows:**
  * *2a. Transaction Failure:* If any part of the write fails, the database rolls back completely so no partial ledger entry is saved.
  * *2b. Attempt to Edit or Delete Entry:* Any attempt to alter or delete an existing ledger entry is refused; corrections require a new reversing ledger entry.

---

## Module 2: Biller Catalog (UC-06 to UC-07)

### UC-06: Manage Billers and Services (FR-6)
* **Primary Actor:** Admin
* **Module:** Biller Catalog
* **Preconditions:** User is authenticated with Admin privileges.
* **Main Success Scenario:**
  1. Admin submits details to add, edit, or disable a biller or service (biller name, service category, required input fields, minimum amount, maximum amount, active status).
  2. System validates the input and saves the biller/service configuration.
  3. System records the action in the audit log (who, when, what changed).
* **Alternative / Exception Flows:**
  * *1a. Disable Biller:* When an admin disables an active biller, it disappears from the customer catalog and new inquiries/payments are refused (`"service not available"`), while payments already in progress continue to their final state.
  * *1b. Non-Admin User:* System refuses the request immediately.

### UC-07: View Active Billers and Required Input Fields (FR-7)
* **Primary Actor:** Customer
* **Module:** Biller Catalog
* **Preconditions:** Customer is authenticated.
* **Main Success Scenario:**
  1. Customer requests the list of billers.
  2. System retrieves only `active` billers grouped by service category (electricity, water, mobile top-up, internet).
  3. Customer selects a specific service/biller (e.g., ElectroCo or TopUpNet).
  4. System returns the service's configured input fields (e.g., `meter number` for electricity, `phone number` for mobile top-up) along with field formats and configured minimum/maximum payment limits.
* **Alternative / Exception Flows:**
  * *2a. Disabled Billers:* Disabled billers are excluded from the returned list.

---

## Module 3: Payment Processing, Biller Integration & Fees (UC-08 to UC-18)

### UC-08: Run Bill Inquiry and Calculate Fee Quote (FR-8)
* **Primary Actor:** Customer
* **Module:** Payment Processing, Biller Integration, Fees and Commissions
* **Preconditions:** Selected biller/service is active; customer provides required input fields (e.g., meter number) or top-up amount.
* **Main Success Scenario:**
  1. Customer submits a bill inquiry request.
  2. System queries the biller via Biller Integration to retrieve the bill amount due (for ElectroCo or AquaCo) or accepts the customer-entered amount (for TopUpNet mobile top-up).
  3. Fees and Commissions calculates the service fee using exact decimal rules (e.g., `2.50` EGP for electricity/water, `1.5%` with minimum `1.00` EGP for mobile, `0.00` EGP during an active promotion).
  4. System displays the `bill amount`, `service fee`, and `total` (`amount + fee`) without moving any wallet funds.
* **Alternative / Exception Flows:**
  * *2a. Invalid Meter/Account or Biller Unavailable:* Biller returns an error or cannot be reached; system displays a clear error reason and prevents starting a payment from this inquiry.
  * *2b. Biller Without Live Inquiry:* For batch-only billers (such as NetCo), live bill inquiry is not supported.

### UC-09: Pay a Bill from Wallet (FR-9)
* **Primary Actor:** Customer
* **Module:** Payment Processing (orchestrating Accounts and Wallet, Fraud Checks, Biller Integration, Fees and Commissions, Notifications)
* **Preconditions:** Customer has a valid bill inquiry quote and sufficient available wallet funds.
* **Main Success Scenario:**
  1. Customer confirms payment with a unique `idempotency key`.
  2. System verifies the `idempotency key` (UC-10) and creates a payment in state `Initiated`.
  3. System runs Fraud Checks (daily limit, single-payment limit, velocity rule, blocked status) and verifies available wallet funds cover `bill amount + service fee`.
  4. System moves the exact total from `available` to `held` via a ledger entry (`Initiated` $\rightarrow$ `FundsHeld`).
  5. System sends the payment request to the biller with a unique reference (`FundsHeld` $\rightarrow$ `SentToBiller`).
  6. Biller confirms payment; system transitions state to `Completed`, converts the hold into a final charge, credits PayLink's service fee income (and agent commission if applicable), and triggers SMS/push notifications.
* **Alternative / Exception Flows:**
  * *3a. Insufficient Funds or Fraud/Limit Check Fails:* Payment transitions to `Rejected` (`Initiated` $\rightarrow$ `Rejected`); no hold is placed and the biller is not called.
  * *6a. Biller Refuses Payment:* Payment transitions `SentToBiller` $\rightarrow$ `Failed`, the hold is released back to `available` (`Failed` $\rightarrow$ `Refunded`), and failure notifications are sent.
  * *1a. Expired or Changed Quote:* System rejects the confirmation and prompts the customer to run a new bill inquiry.

### UC-10: Handle Duplicate Payment Requests via Idempotency Key (FR-10)
* **Primary Actor:** Customer (Mobile App / Client)
* **Module:** Payment Processing
* **Preconditions:** Customer submits a payment request with an `idempotency key`.
* **Main Success Scenario:**
  1. System checks if the `idempotency key` already exists for the customer's account.
  2. If the key exists with matching payment details, the system returns the existing payment's reference and current state without creating a new payment, hold, charge, or biller call.
* **Alternative / Exception Flows:**
  * *1a. Simultaneous Identical Requests:* Database uniqueness constraints ensure only one request initializes the payment while the concurrent duplicate reads and returns that same payment record.
  * *1b. Key Reused with Different Payload:* System rejects the request as an idempotency key conflict without moving money.

### UC-11: Enforce Payment Life Cycle State Transitions (FR-11)
* **Primary Actor:** System
* **Module:** Payment Processing
* **Preconditions:** A payment record exists in a valid state.
* **Main Success Scenario:**
  1. An event occurs (fraud check pass/fail, dispatch to biller, biller response, timeout, callback, reconciliation, or hold release).
  2. System validates that the transition is explicitly permitted by the payment life cycle:
     * `Initiated` $\rightarrow$ `FundsHeld` or `Rejected`
     * `FundsHeld` $\rightarrow$ `SentToBiller`
     * `SentToBiller` $\rightarrow$ `Completed`, `Failed`, or `Unknown`
     * `Unknown` $\rightarrow$ `Completed` or `Failed`
     * `Failed` $\rightarrow$ `Refunded`
  3. System saves the new state and records the state change timestamp.
* **Alternative / Exception Flows:**
  * *2a. Invalid Transition or Final State:* If a payment is in a final state (`Completed`, `Rejected`, `Refunded`) or an illegal transition is attempted, the system refuses the state change and performs no money movement.

### UC-12: Hold Funds Before Calling Biller and Release on Failure (FR-12)
* **Primary Actor:** System
* **Module:** Accounts and Wallet, Payment Processing
* **Preconditions:** Payment is `Initiated` and passes all fraud and limit checks.
* **Main Success Scenario:**
  1. System atomically creates a hold ledger entry moving the exact total (`amount + fee`) from `available` to `held` (`Initiated` $\rightarrow$ `FundsHeld`) before contacting the biller; total wallet value (`available + held`) remains unchanged.
  2. Upon biller confirmation (`Completed`), system consumes the hold via balanced ledger postings for bill principal and fee income.
* **Alternative / Exception Flows:**
  * *2a. Biller Refuses (`Failed`):* System releases the full hold back to the customer's `available` balance via a reversing ledger entry and transitions the payment from `Failed` $\rightarrow$ `Refunded`.
  * *1a. Concurrent Requests Exceeding Balance:* Atomic database locking ensures only one payment holds the funds; the competing payment is `Rejected` (`Initiated` $\rightarrow$ `Rejected`) so the available balance never goes negative.
  * *2b. Payment Enters `Unknown`:* Funds remain `held`; money is never released on a timeout alone.

### UC-13: Handle Biller Timeout and Re-Query Unknown Payments (FR-13)
* **Primary Actor:** System (Scheduler / Retry Worker)
* **Module:** Payment Processing, Biller Integration
* **Preconditions:** Payment is in state `SentToBiller` and the configured live biller timeout (`10` seconds) expires without a final response.
* **Main Success Scenario:**
  1. System transitions the payment from `SentToBiller` $\rightarrow$ `Unknown`, keeps the funds `held`, and informs the customer that the payment is processing.
  2. System schedules up to `3` status re-queries using the original payment reference at configured intervals (`1` minute, `5` minutes, and `15` minutes).
  3. If a re-query returns confirmation, the payment transitions `Unknown` $\rightarrow$ `Completed` and captures the hold.
  4. If a re-query returns refusal, the payment transitions `Unknown` $\rightarrow$ `Failed`, releases the hold, and transitions `Failed` $\rightarrow$ `Refunded`.
* **Alternative / Exception Flows:**
  * *4a. All 3 Retries Inconclusive:* Payment remains in `Unknown` with funds still `held` until daily reconciliation (UC-26) resolves it.

### UC-14: Process Asynchronous Biller Callbacks (FR-14)
* **Primary Actor:** TopUpNet (External Biller)
* **Module:** Biller Integration, Payment Processing
* **Preconditions:** Payment was accepted asynchronously by TopUpNet (`SentToBiller` or `Unknown`).
* **Main Success Scenario:**
  1. TopUpNet calls PayLink's callback endpoint with the payment reference and final status (`"success"` or `"failed"`).
  2. System matches the callback to the existing payment record.
  3. If `"success"`, system transitions the payment to `Completed`, captures the held funds once, and triggers completion notifications.
  4. If `"failed"`, system transitions the payment to `Failed`, releases the hold back to the wallet, transitions to `Refunded`, and triggers failure notifications.
* **Alternative / Exception Flows:**
  * *2a. Duplicate Callback:* If the payment has already reached `Completed` or `Refunded`, the system ignores the duplicate callback, logs it, and makes no duplicate ledger or notification entries.
  * *2b. Unmatched or Contradictory Callback:* System makes no state or money changes and logs the event for support investigation.

### UC-15: Integrate Multiple Billers via Unified Payment Flow (FR-15)
* **Primary Actor:** System
* **Module:** Biller Integration
* **Preconditions:** Billers (ElectroCo, AquaCo, TopUpNet, and optionally NetCo) are configured in the system.
* **Main Success Scenario:**
  1. Payment Processing invokes a uniform internal biller interface for inquiry or payment.
  2. The selected biller's integration translates the request into the biller's native protocol:
     * **ElectroCo:** Synchronous REST/JSON.
     * **AquaCo:** Synchronous SOAP-style XML over HTTP (rejects payments above bill amount).
     * **TopUpNet:** Asynchronous REST/JSON with callback handling.
     * **NetCo (Optional):** Daily batch CSV file upload and next-day result file.
  3. The integration translates the biller's response or error code back into PayLink's standard outcome (`Confirmed`, `Refused`, or `Accepted/Pending`).
* **Alternative / Exception Flows:**
  * *3a. Single Biller Outage:* An error or timeout from one biller affects only payments to that biller; payments to other billers continue unaffected.
  * *1a. Adding a New Biller:* Adding a new biller requires adding only its integration and configuration without modifying other modules.

### UC-16: Calculate Service Fees and Apply Promotions (FR-16)
* **Primary Actor:** System
* **Module:** Fees and Commissions
* **Preconditions:** Biller, payment amount, and current timestamp are provided.
* **Main Success Scenario:**
  1. System checks if an active promotion applies to the selected biller (current time falls within configured promotion start and end dates).
  2. If a promotion is active, the service fee is set to `0.00` EGP.
  3. Otherwise, the system calculates the exact decimal fee from configuration:
     * **Electricity / Water:** Fixed `2.50` EGP.
     * **Mobile Top-Up:** `1.5%` of the bill amount, with a minimum of `1.00` EGP.
     * **Internet:** Tiered (`2.00` EGP for amounts up to `200.00` EGP; `4.00` EGP for amounts above `200.00` EGP).
  4. System returns the exact decimal fee.

### UC-17: Process Agent-Assisted Payment and Commission (FR-17)
* **Primary Actor:** Agent
* **Module:** Payment Processing, Fees and Commissions, Accounts and Wallet
* **Preconditions:** Agent is authenticated; customer account is identified and has sufficient funds.
* **Main Success Scenario:**
  1. Agent initiates and confirms a bill payment on behalf of a customer.
  2. System executes standard fraud checks, holds funds (`Initiated` $\rightarrow$ `FundsHeld`), and calls the biller (`SentToBiller`).
  3. When the biller confirms (`Completed`), the system calculates the agent's commission as `40%` of the collected service fee using exact decimal math.
  4. System credits the commission amount to the agent's wallet via a ledger entry and writes an audit record.
* **Alternative / Exception Flows:**
  * *3a. Zero Fee (Promotion):* If the service fee is `0.00` EGP, the commission is `0.00` EGP.
  * *3b. Payment Not Completed:* If the payment is `Rejected`, `Failed`, `Unknown`, or `Refunded`, no commission is credited.

### UC-18: Enforce Single-Payment and Daily Limits (FR-18)
* **Primary Actor:** System
* **Module:** Fraud Checks, Payment Processing
* **Preconditions:** Payment is in state `Initiated`.
* **Main Success Scenario:**
  1. System checks that the payment amount is within the configured single-payment range (`5.00` EGP minimum to `10,000.00` EGP maximum).
  2. System sums the customer's qualifying payments for the current day and verifies that adding the new payment does not exceed their verification tier's daily limit (`5,000.00` EGP for `Basic`, `30,000.00` EGP for `Verified`).
  3. System passes the limit check and proceeds to wallet fund reservation.
* **Alternative / Exception Flows:**
  * *1a. Outside Single-Payment Range:* Payment transitions to `Rejected` with a clear reason (`"amount below minimum"` or `"amount exceeds single payment limit"`).
  * *2a. Daily Limit Exceeded:* Payment transitions to `Rejected` with reason `"daily payment limit exceeded"`; no hold is placed.

---

## Module 4: Fraud, Support, Notifications, Audit & Reconciliation (UC-19 to UC-28)

### UC-19: Enforce Velocity Limit and Temporary Account Block (FR-19)
* **Primary Actor:** System
* **Module:** Fraud Checks
* **Preconditions:** Account initiates a payment (`Initiated`).
* **Main Success Scenario:**
  1. System checks if the account currently has an active temporary velocity block.
  2. System counts the number of payments initiated by the account within the last `60` seconds (configured window).
  3. If the count is `5` or fewer, the velocity check passes.
* **Alternative / Exception Flows:**
  * *2a. More Than 5 Payments in 60 Seconds:* On the 6th attempt within `60` seconds, the system blocks the account for `10` minutes (configured duration), transitions the payment to `Rejected` (`"too many payments"`), and places no hold.
  * *1a. Account Temporarily Blocked:* Any payment attempted during the `10`-minute block is immediately `Rejected` (`"account temporarily blocked"`). After `10` minutes expire, the block automatically lifts.

### UC-20: Search Payment and View Full History (FR-20)
* **Primary Actor:** Support Employee
* **Module:** Payment Processing, Accounts and Wallet
* **Preconditions:** Support employee is authenticated.
* **Main Success Scenario:**
  1. Support employee searches for a payment by its unique reference.
  2. System retrieves the payment details (biller, amount, fee, total, current state).
  3. System retrieves the chronological history of all state transitions with timestamps and all associated ledger entries (holds, charges, releases, refunds).
  4. System displays the read-only payment timeline without altering any balances.
* **Alternative / Exception Flows:**
  * *2a. Reference Not Found:* System displays `"payment not found"`.

### UC-21: Manually Block and Unblock Customer Account (FR-21)
* **Primary Actor:** Support Employee
* **Module:** Accounts and Wallet, Fraud Checks
* **Preconditions:** Support employee is authenticated; target customer account exists.
* **Main Success Scenario:**
  1. Support employee selects an account and submits a block (or unblock) request with a mandatory reason.
  2. System updates the account's blocked status.
  3. System records the action in the audit log (support employee ID, timestamp, reason, old/new status) without creating any ledger entries.
  4. While blocked, Fraud Checks immediately rejects any new payment initiated by the account (`Initiated` $\rightarrow$ `Rejected` with reason `"account blocked"`).

### UC-22: Send SMS and Push Notifications on Payment Outcome (FR-22)
* **Primary Actor:** System
* **Module:** Notifications
* **Preconditions:** A payment reaches a definitive outcome (`Completed` or `Failed`).
* **Main Success Scenario:**
  1. Upon saving the `Completed` state, the system formats SMS and push messages using configured templates showing the bill amount, fee, total paid, and reference.
  2. System dispatches the SMS and push notifications to the customer.
* **Alternative / Exception Flows:**
  * *1a. Payment Failed:* Upon saving `Failed`, system sends SMS and push messages explaining the failure reason (e.g., biller refusal).
  * *1b. Payment Unknown:* No final outcome notification is sent while the payment is `Unknown`.
  * *2a. Notification Provider Down:* The payment remains `Completed` (or `Failed`), wallet balances are unaffected, and the failed notification is queued for retry (UC-23).

### UC-23: Retry Failed Notifications (FR-23)
* **Primary Actor:** System (Notification Worker)
* **Module:** Notifications
* **Preconditions:** An initial SMS or email notification attempt failed.
* **Main Success Scenario:**
  1. System retries sending the failed notification up to `3` times (configured limit).
  2. If a retry succeeds, the system marks the notification as `delivered` and stops further retries.
* **Alternative / Exception Flows:**
  * *1a. All 3 Retries Fail:* System marks the notification as `undelivered`, logs the failure, and leaves the associated payment's state and ledger entries untouched.

### UC-24: Edit Fees and Limits Configuration at Runtime (FR-24)
* **Primary Actor:** Admin
* **Module:** Fees and Commissions, Fraud Checks
* **Preconditions:** User is authenticated as an Admin.
* **Main Success Scenario:**
  1. Admin updates configurable business rules (fee amounts, percentages, tiers, promotion start/end dates, or single/daily payment limits).
  2. System validates that amounts are non-negative exact decimals, minimums do not exceed maximums, and promotion end dates are after start dates.
  3. System saves the updated configuration so subsequent payments use the new values immediately without redeploying.
  4. System writes an audit log entry recording who made the change, when, the old value, and the new value.
* **Alternative / Exception Flows:**
  * *2a. Invalid Input or Unauthorized User:* System rejects the update with a clear validation error and preserves the existing configuration values.

### UC-25: Write Immutable Audit Log Entries (FR-25)
* **Primary Actor:** System
* **Module:** Accounts and Wallet, Payment Processing
* **Preconditions:** Any money movement or administrative/support action occurs.
* **Main Success Scenario:**
  1. Whenever a ledger entry is created (top-up, hold, charge, release, refund, fee income, commission) or an admin/support action occurs (biller edit, fee/limit edit, account block/unblock, verification approval, refund approval), the system creates an audit record in the same database transaction.
  2. The audit record captures **who** performed it (user ID or `"system"`), **when** (timestamp), **why** (event/reason), exact decimal amounts, and before/after values.
* **Alternative / Exception Flows:**
  * *2a. Attempt to Modify or Delete Audit Record:* System refuses any update or delete operation on audit records.

### UC-26: Run Daily Settlement Reconciliation Report (FR-26)
* **Primary Actor:** System / Support Employee
* **Module:** Reconciliation
* **Preconditions:** A biller's daily settlement file is available for a given date.
* **Main Success Scenario:**
  1. System ingests the biller's settlement file and compares every record against PayLink's payments for that biller and date using exact decimal amounts.
  2. For any payment currently in `Unknown`:
     * If listed as paid in the settlement file, system transitions it `Unknown` $\rightarrow$ `Completed` and captures the hold.
     * If confirmed absent from the settled window, system transitions it `Unknown` $\rightarrow$ `Failed`, releases the hold, and transitions `Failed` $\rightarrow$ `Refunded`.
  3. System flags all discrepancies (missing in PayLink, missing in settlement file, amount mismatch, or listed in settlement file while marked `Failed` in PayLink) without moving money automatically on discrepancies.
  4. System generates the daily reconciliation report for support review.

### UC-27: Request and Approve Refund for Completed Payment (FR-27)
* **Primary Actor:** Customer (Initiator) and Support Employee (Approver)
* **Module:** Accounts and Wallet, Payment Processing
* **Preconditions:** A payment is in state `Completed` and has no existing pending or approved refund request.
* **Main Success Scenario:**
  1. Customer submits a refund request for the `Completed` payment with a reason.
  2. System saves the refund request as `pending` without moving any money (note: in the core payment life cycle, `Completed` is a final state, so post-completion refunds are tracked as a linked refund request rather than reversing failed-payment holds).
  3. Support employee reviews the request and approves it.
  4. System creates a single reversing refund ledger entry crediting the exact decimal amount back to the customer's `available` wallet balance, marks the refund request `approved`, and writes an audit log entry.
* **Alternative / Exception Flows:**
  * *1a. Payment Not Completed or Already Refunded:* System refuses the request with a clear reason.
  * *3a. Support Declines Request:* Support declines with a reason; system marks the request `declined`, moves no money, and logs the decision in the audit log.

### UC-28: View Daily Business Totals Report (FR-28)
* **Primary Actor:** Admin
* **Module:** Reconciliation
* **Preconditions:** User is authenticated as an Admin.
* **Main Success Scenario:**
  1. Admin selects a target date and requests the daily summary.
  2. System queries completed payments, failed payments, and ledger entries for that date.
  3. System computes exact decimal totals per biller: count and total amount of `Completed` payments, total service fees earned, total agent commissions paid, and count of `Failed` payments.
  4. System displays the summary report.
* **Alternative / Exception Flows:**
  * *2a. Day With No Activity:* System returns `0` counts and `0.00` EGP totals cleanly without errors.
  * *1a. Non-Admin User:* System refuses access.