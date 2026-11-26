# PayLink — Ambiguities, Questions & Decisions

## 1. Purpose

This document records details that the student brief does not fully define and that could lead teammates to implement different behaviour. It records the current working choices, their approval status, and questions that still need instructor confirmation. It separates:

- **Confirmed requirement:** explicitly stated in the brief; not changed without instructor clarification (section 2).
- **Ambiguity and working choice:** something the brief leaves open, with the current project choice and its review status (section 3).
- **Open question for the instructor:** decisions that are team assumptions and should be confirmed (section 5).

Items A-01 to A-23 were found while analysing the brief for the requirements pack. Questions found while writing stories FR-10 to FR-28 are added at the end of the table in section 3, using the next number (A-24, A-25, ...). The current submitter has approved D-01 to D-11 as working choices; each still needs the independent pull-request review described in section 4 before it is called team-confirmed.

## 2. Confirmed facts — not open questions

The following are already specified in the brief:

1. Basic daily payment limit: **5,000 EGP**; Verified daily payment limit: **30,000 EGP**.
2. Single-payment minimum and maximum: **5 EGP** and **10,000 EGP**.
3. Electricity/water fee: **2.50 EGP** fixed.
4. Mobile fee: **1.5%**, minimum **1 EGP**.
5. Internet fee: **2 EGP up to 200 EGP**, **4 EGP above 200 EGP**.
6. Promotion: zero fee for one chosen biller during configurable start and end dates.
7. Agent commission: **40% of the service fee**, credited to the agent wallet when the payment completes.
8. Money uses exact decimal types, never floating point.
9. Live biller timeout: **10 seconds**; a timeout changes the payment state to **Unknown**.
10. An Unknown payment is re-queried up to three times after **1, 5 and 15 minutes**, then waits for reconciliation.
11. Unknown payments are not refunded automatically; money returns only when the system is sure the biller did not receive the payment.
12. A failed SMS or email is retried three times, then marked undelivered.
13. Priorities of FR-1 to FR-9: FR-1 Must; FR-2 Should; FR-3 to FR-9 Must.
14. Required billers are ElectroCo, AquaCo and TopUpNet; the NetCo batch is optional.
15. The wallet is charged the **total** (bill amount plus service fee): the brief's payment walkthrough holds 352.50 EGP for a 350.00 EGP bill with a 2.50 EGP fee.
16. Velocity rule: more than 5 payments in 60 seconds from one account blocks it for 10 minutes.

## 3. Ambiguities and decisions

| ID | Area | Question or ambiguity | Options considered | Decision | Affects |
|---|---|---|---|---|---|
| A-01 | Registration | Which customer fields are mandatory at registration? | A: name, phone number, password. B: also national ID. | **A.** Name, phone number and password. No identity document is stored; verification is simulated (A-04). | FR-1 |
| A-02 | Registration | What makes an account unique? | A: phone number. B: email. | **A.** The phone number is the unique login identifier. A second registration with the same number is rejected. | FR-1 |
| A-03 | Authentication | Which authentication method is used, and which roles exist? | A: server sessions. B: token-based login. | **B.** Token-based login with the roles CUSTOMER, AGENT, SUPPORT and ADMIN. Details go into an architecture decision record. | All |
| A-04 | Verification (FR-2) | Who changes Basic to Verified, and how? | A: automatic after a form. B: admin approves a simulated request. | **B.** The customer submits a simulated request (no real documents) and an admin approves it. The new limit applies at once. | FR-2 |
| A-05 | Wallet | When is the wallet created? | A: at registration. B: separate operation. | **A.** One wallet per customer is created at registration with available 0.00 and held 0.00 EGP. | FR-1, FR-3 |
| A-06 | Top-up (FR-4) | How does the simulated card behave? | A: random result. B: deterministic mock. | **B.** The mock gateway approves one documented test card and declines another, so tests can trigger both outcomes. | FR-4 |
| A-07 | Top-up (FR-4) | What does an agent cash top-up record? | A: only the amount. B: amount, agent and reference. | **B.** The wallet is credited only after the agent explicitly records the cash; the ledger entry shows the agent and a reference. | FR-4 |
| A-08 | Top-up limits | The brief gives no limit for top-ups. | A: invent a maximum. B: only require amount greater than 0. | **B.** A top-up must be greater than 0.00 EGP; no maximum is invented. Top-ups do not count towards the daily payment limit. To confirm with the instructor (section 5). | FR-4 |
| A-09 | Ledger | How is the ledger organised, and what are the entry types? | A: update balances and keep a log. B: the ledger is the only source of truth. | **B.** Entries are never edited or deleted; mistakes are fixed by reversing entries. Types: TOPUP, HOLD, RELEASE, CHARGE, FEE_INCOME, COMMISSION, REFUND. HOLD moves money from available to held, RELEASE moves it back and CHARGE removes it from held. Fee income goes to a PayLink system wallet and commission to the agent's wallet. | FR-5, FR-16, FR-17 |
| A-10 | Ledger | Must the ledger entries and the related wallet and payment updates succeed together? | A: best effort. B: one database transaction. | **B.** One database transaction per money movement; if it fails, nothing is written. | FR-5, FR-9 |
| A-11 | History (FR-3) | What does the transaction history show? | A: ledger entries. B: payments only. | **A.** Ledger entries, newest first and paged, each with date and time, type, amount and payment reference (when there is one). | FR-3 |
| A-12 | Catalog (FR-6/7) | Which input fields does each service require, and where are they defined? | A: fixed in code. B: stored in configuration. | **B.** Each service has a list of fields (name, label, format, required), so a new biller needs no code change. Examples: meter number, phone number. The AquaCo field is an assumption (see section 5). | FR-6, FR-7 |
| A-13 | Catalog (FR-6) | What happens to payments in progress when a biller is disabled? | A: cancel them. B: let them finish. | **B.** New inquiries and payments are refused with "service not available"; payments already in progress continue to a final state. | FR-6 |
| A-14 | Inquiry (FR-8/9) | How long is an inquiry valid, and what if the bill changes before payment? | A: no check. B: payment references the inquiry and is re-checked. | **B.** The payment carries the inquiry reference. If the bill amount changed or the inquiry expired (default 10 minutes, configurable; team assumption), the payment is not sent to the biller and the customer runs the inquiry again. | FR-8, FR-9 |
| A-15 | NetCo (FR-8/15) | NetCo has no live inquiry. How does FR-8 apply? | A: build a live inquiry anyway. B: keep NetCo out of the live inquiry flow. | **B.** NetCo is optional and is not covered by FR-8. | FR-8, FR-15 |
| A-16 | TopUpNet (FR-8) | TopUpNet is a mobile top-up: where does the amount come from? | A: from the biller. B: entered by the customer. | **B.** The customer enters the amount; the inquiry validates it and calculates the fee (1.5%, minimum 1 EGP). | FR-8 |
| A-17 | Fees (FR-8/16) | Which rounding mode and scale are used for fees? | A: float. B: exact decimals with a fixed rounding. | **B.** Exact decimals, two decimal places, rounding half up; the mobile fee is rounded first and then the 1 EGP minimum is applied. | FR-8, FR-16 |
| A-18 | Promotion | Are the promotion start and end inclusive, and in which time zone? | A: UTC. B: Africa/Cairo. | **B.** Africa/Cairo time; the start and end dates are both inclusive (the whole end day counts). | FR-8, FR-16 |
| A-19 | Payment (FR-9) | Can a customer pay part of a bill? | A: allow partial payments. B: full amount only. | **B.** Bills (electricity, water) are paid in full; AquaCo rejects amounts above the bill anyway. Mobile top-ups use a free amount inside the 5 to 10,000 EGP range. | FR-9 |
| A-20 | Payment (FR-9) | What happens when the wallet cannot cover the total? | A: hold what is available. B: reject before holding. | **B.** The payment is Rejected with the reason "insufficient funds" before any hold is made and before the biller is called. | FR-9 |
| A-21 | Payment status | What message does the customer see for Completed, Failed and Unknown? | A: one generic message. B: one clear message per state. | **B.** Completed shows the payment reference; Failed shows the reason and says the money is returned; Unknown says the payment is still being processed and never implies success or failure. | FR-9, FR-22 |
| A-22 | Daily limit | What does the daily limit count, and what is a day? | A: bill amount only. B: bill amount plus fee. | **A.** The bill amount without the fee, counting payments in FundsHeld, SentToBiller, Unknown and Completed and ignoring Rejected, Failed and Refunded. A day is the calendar day in Africa/Cairo time. The same rule is used in FR-18. | FR-18 |
| A-23 | Permissions | Who may see which data? | A: everyone sees all. B: role-based access. | **B.** A customer sees only their own wallet and history; support can search payments and block or unblock accounts; admin manages the catalog, fees and limits; an agent can record top-ups and pay for customers. | All |
| A-24 | FR-27 | `Completed` is a final state in section 2.5, and `Refunded` can only come from `Failed`. A refund of a completed payment does not fit the life cycle. | — | The payment stays `Completed`. The refund is a separate request (pending, approved, declined). Approval adds one REFUND ledger entry. No new payment transition is added. | FR-27 |
| A-25 | FR-27 | It is not stated how much is refunded, whether the fee comes back, whether an agent's commission is reversed, or who pays the refund. | — | The customer gets the exact total paid (amount plus fee) in the wallet that was charged. The PayLink system wallet pays it. The commission is not reversed. | FR-27 |
| A-26 | FR-19 | "More than 5 payments in 60 seconds": it is not stated which payments count or which one starts the block. | — | Every payment the account starts counts, in a rolling 60-second window. The 6th is `Rejected` and starts the 10-minute block. | FR-19 |
| A-27 | FR-19 | The rule says "one account", but an agent can legitimately pay for many customers in one minute. | — | The same rule applies to every account, including agents, until the instructor answers. | FR-19 |
| A-28 | FR-19, FR-21 | It is not stated what a block stops, what happens to payments in progress, or whether support can lift a velocity block. | — | A block only rejects new payments. Payments in progress finish normally and failed-payment money still returns. A support unblock also clears a velocity block. A reason is required when support blocks. | FR-19, FR-21 |
| A-29 | FR-20 | "Reference" and "full history" are not defined. | — | The reference is the unique payment reference sent to the biller. Full history is every state change with its time plus the linked ledger entries, so state changes must be stored. | FR-20 |
| A-30 | FR-22, FR-23 | The channels do not match. FR-22 sends SMS and push, the brief's retry rule says "SMS or email", and no FR sends email. The retry delay is not given. | — | The retry rule covers every channel. It means 1 first attempt plus 3 retries. The delay is a configuration value. Only `Completed` and `Failed` send an SMS and a push message. | FR-22, FR-23 |
| A-31 | FR-24 | "Fee and limit values" is not defined, and it is not stated what happens if a fee changes between a customer's inquiry and the payment. | — | Editable: limits, fees and tiers, promotion, commission percentage, velocity numbers. Not editable: rounding, biller timeout and retry rules. If the fee changes after the inquiry, the customer runs the inquiry again (same as a changed bill in A-14). | FR-24 |
| A-32 | FR-25 | "Money movement" and "admin action" are not defined, and the relation to the ledger is not stated. | — | Every ledger entry type counts, plus support actions (block, unblock, refund approval). The audit record is saved in the same transaction as its ledger entry. Automatic events use `SYSTEM` as the actor. | FR-25 |
| A-33 | FR-26 | The settlement file has no format, no list of billers that send one, and no day cut-off. | — | Each line holds the payment reference, amount and result. `Unknown` payments become `Completed` if listed and `Failed` if not. Every other difference is flagged and moves no money. A missing file is reported as "not received". | FR-26 |
| A-34 | Daily limit (payments review A1) | Do the single and daily limits include the fee, what is a day, and which payment states use the daily allowance? | — | **Submitter-approved working choice (D-05).** Limits count the bill amount without the fee. A day is the Africa/Cairo calendar day. The allowance is reserved atomically with the wallet hold; FundsHeld, SentToBiller, Unknown and Completed count. Rejected, Failed and Refunded do not. Ask the instructor to confirm this assumption. | FR-12, FR-18 |
| A-35 | Rounding and promotion dates (payments review A2) | How are fractions of a piaster rounded, and is the promotion end date included? | — | **Submitter-approved working choice (D-06).** Store EGP to two decimal places and round fees and commission half-up to two decimals. For mobile, round the 1.5% fee first, then apply the 1 EGP minimum. Promotion start and end dates are inclusive in Africa/Cairo time, consistent with A-18. | FR-16 |
| A-36 | Retry timing and TopUpNet (payments review A3) | From when do the retry delays of 1, 5 and 15 minutes count, and what deadline does TopUpNet have, since it answers after minutes? | — | **Submitter-approved working choice (D-07).** Query at 1, 5 and 15 minutes after entering Unknown. TopUpNet's accepted response remains SentToBiller until the general 10-second timeout; it then becomes Unknown. A valid callback can resolve SentToBiller or Unknown. Ask the instructor whether TopUpNet has a different timeout contract. | FR-13, FR-14 |
| A-37 | Idempotency keys (payments review A4) | What is the scope and lifetime of an idempotency key, and what happens if the same key is sent with a different request? | — | **Submitter-approved working choice (D-08).** A key is scoped to a customer. Reuse with the same request fingerprint returns the original result; reuse with a different payload is rejected. Keep the key with its payment record for the record's lifetime and never reuse it. Each biller request uses a stable reference so status can be queried. | FR-10, FR-13 |
| A-38 | Callbacks and settlement files (payments review A5) | How is a callback checked, and is one settlement file enough to decide that a payment was not received? | — | **Submitter-approved working choice (D-09).** Mock callbacks use HMAC-SHA-256 verification, a unique event ID and a matching payment reference; duplicate event IDs are ignored. A settlement file can establish non-payment only if it is valid, complete for the biller and settlement period, and its contract explicitly defines absence as no payment. Otherwise flag the mismatch and keep the payment Unknown. | FR-14, FR-26 |
| A-39 | Agent payments and refunds (payments review A6) | Which wallet pays when an agent pays for a customer, and how does a refund of a Completed payment fit the life cycle? | — | **Submitter-approved working choices (D-10, D-11).** An agent payment debits the identified customer's wallet only after customer authorization; agent commission is credited after completion. A refund of a Completed payment is a separate support-approved refund request: the original payment remains Completed, the full amount and fee return to the original wallet, and the original commission is not reversed. Completed to Refunded is never added to the payment life cycle. Ask the instructor to confirm the FR-27 treatment. | FR-17, FR-27 |

## 4. Decision log

Items A-01 to A-39 record the requirements decisions and working choices. D-01 to D-11 below track submitter approval and the required independent review. Items marked as assumptions or listed in section 5 still need instructor confirmation.

| Decision | Working decision | Decided by | Date | Status |
|---|---|---|---|---|
| D-01 | Registration uses name, unique phone number and password; create the wallet at registration (A-01, A-02, A-05). | Mahmoud Sultan | 2026-11-24 | Submitter-approved 2026-11-26; second-team review pending |
| D-02 | Verification is a simulated request approved by an admin (A-04). | Mahmoud Sultan | 2026-11-24 | Submitter-approved 2026-11-26; second-team review pending |
| D-03 | The immutable ledger is the source of truth; record each money movement in one database transaction (A-09, A-10). | Mahmoud Sultan | 2026-11-24 | Submitter-approved 2026-11-26; second-team review pending |
| D-04 | Daily limit counts bill principal, not the fee, per Africa/Cairo calendar day (A-22). | Mahmoud Sultan | 2026-11-24 | Submitter-approved 2026-11-26; second-team review pending |
| D-05 | Reserve daily allowance atomically with the hold; count FundsHeld, SentToBiller, Unknown and Completed; release it for Failed and do not count Rejected or Refunded (A-34). | Current submitter | 2026-11-26 | Submitter-approved; second-team review pending |
| D-06 | Round EGP fees and commission half-up to two decimal places; mobile fee minimum applies after rounding; promotion start and end dates are inclusive in Africa/Cairo time (A-35). | Current submitter | 2026-11-26 | Submitter-approved; second-team review pending |
| D-07 | Start Unknown status queries 1, 5 and 15 minutes after entering Unknown; TopUpNet uses the 10-second live timeout unless its contract is clarified (A-36). | Current submitter | 2026-11-26 | Submitter-approved; second-team review pending |
| D-08 | Scope idempotency keys to a customer; same key and payload returns the original result, different payload is rejected, and the key remains with its payment record (A-37). | Current submitter | 2026-11-26 | Submitter-approved; second-team review pending |
| D-09 | Verify mock callbacks with HMAC-SHA-256, event ID and payment reference; treat absence in a settlement file as non-payment only when the file is valid and complete under its contract (A-38). | Current submitter | 2026-11-26 | Submitter-approved; second-team review pending |
| D-10 | An authorized agent payment debits the customer's wallet; credit commission only after completion (A-39). | Current submitter | 2026-11-26 | Submitter-approved; second-team review pending |
| D-11 | A completed-payment refund is a separate support-approved request; keep the payment Completed, refund the total to the original wallet, and do not reverse commission (A-39). | Current submitter | 2026-11-26 | Submitter-approved; second-team review pending |

"Submitter-approved" records the current submitter's choice; it does not claim team agreement. Change the status to "Confirmed" and add the reviewing teammate's name and date only after a second team member approves the pull request. If the instructor gives a different answer, update the decision and all dependent files.

## 5. Questions to send to the instructor (priority order)

1. **Top-ups (A-08):** Is a positive amount with no maximum acceptable, and should top-ups be excluded from the daily payment limit?
2. **Daily limit (A-22, A-34):** Is it acceptable to count bill principal without the fee, use the Africa/Cairo calendar day, and reserve the allowance while a payment is held or Unknown?
3. **Inquiry validity (A-14):** Is the configurable 10-minute validity period acceptable?
4. **Authentication (A-03):** Is token-based login with CUSTOMER, AGENT, SUPPORT and ADMIN roles acceptable for this project?
5. **Rounding and promotion dates (A-17, A-18, A-35):** Is half-up rounding to two decimal places acceptable, with the mobile minimum applied after rounding and both promotion dates inclusive in Africa/Cairo time?
6. **Timeout and retries (A-36):** Should TopUpNet use the general 10-second live timeout even though it sends its final callback minutes later, with status queries 1, 5 and 15 minutes after Unknown?
7. **Idempotency and callbacks (A-37, A-38):** Are customer-scoped keys retained with payment records and HMAC-SHA-256 mock callbacks acceptable? What file marker should identify a complete settlement file?
8. **Agent wallet and refund (A-39):** Is it acceptable for an authorized agent payment to debit the customer's wallet, and for a completed-payment refund to be a separate support-approved request that returns the total without reversing commission?
9. **Notifications (A-30):** Should the three retries apply to push as well as SMS/email, and what retry delay should be used?
