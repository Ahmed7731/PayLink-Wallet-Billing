# PayLink — Ambiguities, Questions & Decisions

## 1. Purpose

This document records details that the student brief does not fully define and that could lead teammates to implement different behaviour. For each item we give the question, the options we considered, and the decision we adopted so that everyone builds the same thing. It separates:

- **Confirmed requirement:** explicitly stated in the brief; not changed without instructor clarification (section 2).
- **Ambiguity and decision:** something the brief leaves open, with the decision the team works with (section 3).
- **Open question for the instructor:** decisions that are team assumptions and should be confirmed (section 5).

Items A-01 to A-23 were found while analysing the brief for the requirements pack. Questions found while writing the stories FR-10 to FR-28 are added at the end of the table in section 3, using the next number (A-24, A-25, ...).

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
| A-34 | Daily limit (payments review A1) | Do the single and daily limits include the fee, what is a day, and which payment states use the daily allowance? | — | **Proposed, same as A-22.** Limits count the bill amount without the fee, a day is the calendar day in Africa/Cairo time, and payments in FundsHeld, SentToBiller, Unknown and Completed use the allowance. Rejected, Failed and Refunded do not. The allowance is reserved in the same step that holds the funds, so two requests at the same moment cannot pass the limit together. | FR-12, FR-18 |
| A-35 | Rounding and promotion dates (payments review A2) | How are fractions of a piaster rounded, and is the promotion end date included? | — | **Proposed.** Two decimal places, half-up, rounded once for each fee and each commission (see A-17). The payments review suggested a half-open promotion period, but A-18 says the start and end dates are both included, in Africa/Cairo time. The team follows A-18, and the boundary tests must match it. | FR-16 |
| A-36 | Retry timing and TopUpNet (payments review A3) | From when do the retry delays of 1, 5 and 15 minutes count, and what deadline does TopUpNet have, since it answers after minutes? | — | **Proposed.** The status queries run 1, 5 and 15 minutes after the payment enters Unknown (not added together). A TopUpNet payment that is only accepted stays SentToBiller until the 10-second timeout, then becomes Unknown. The callback can resolve either state. Ask the TA whether TopUpNet has a different deadline. | FR-13, FR-14 |
| A-37 | Idempotency keys (payments review A4) | What is the scope and lifetime of an idempotency key, and what happens if the same key is sent with a different request? | — | **Proposed.** A key belongs to one customer. A fingerprint of the request is stored, and a repeated key with a different request is rejected. How long keys are kept must be agreed. The mock billers need stable payment references and a status inquiry. | FR-10, FR-13 |
| A-38 | Callbacks and settlement files (payments review A5) | How is a callback checked, and is one settlement file enough to decide that a payment was not received? | — | **Proposed.** The callback is verified and its payment reference matched before any result is applied. The signing method is decided in the mock contract. A payment missing from one settlement file is not refunded on that evidence alone: reconciliation must show non-payment for the closed settlement window (see A-33). | FR-14, FR-26 |
| A-39 | Agent payments and refunds (payments review A6) | Which wallet pays when an agent pays for a customer, and how does a refund of a Completed payment fit the life cycle? | — | **Proposed.** An agent payment uses the identified customer's wallet after an authorization step that the team still has to define, and the instructor is asked which wallet pays. A refund of a Completed payment stays a separate request (A-24). Completed to Refunded is never added to the payment life cycle. | FR-17, FR-27 |

## 4. Decision log

Decisions A-01 to A-33 above are the working decisions of the requirements pack, and A-34 to A-39 are proposals from the payments stories (FR-10 to FR-18). The questions A1 to A6 of `payments-review.md` are A-34 to A-39. Those marked "team assumption" or listed in section 5 are waiting for confirmation from the instructor or the team.

| Decision | Final decision | Decided by | Date | Status |
|---|---|---|---|---|
| D-01 | Registration with name, phone number (unique) and password; wallet created at registration (A-01, A-02, A-05) | Mahmoud Sultan | 2026-11-24 | Proposed |
| D-02 | Verification is a simulated request approved by an admin (A-04) | Mahmoud Sultan | 2026-11-24 | Proposed |
| D-03 | The ledger is the only source of truth; entries are immutable and written in one transaction (A-09, A-10) | Mahmoud Sultan | 2026-11-24 | Proposed |
| D-04 | The daily limit counts the bill amount without the fee, per Africa/Cairo day (A-22) | Mahmoud Sultan | 2026-11-24 | Proposed |

A decision changes from Proposed to Confirmed when a second team member approves the pull request that contains it. The Status cell is then updated with that person's name and the date.

## 5. Questions to send to the instructor (priority order)

1. Are there limits for wallet top-ups, and do top-ups count towards the daily limit? (A-08)
2. Does the daily limit count the service fee? (A-22)
3. How long should an inquiry stay valid? We assume 10 minutes. (A-14)
4. Is a token-based login with the four roles acceptable? (A-03)
5. **Refund model (FR-27):** `Completed` is final and FR-11 allows no other transitions. Is it acceptable to keep a refunded payment as `Completed` and track the refund as a separate request?
6. **Refund amount (FR-27):** Should a refund of a completed payment return the service fee, and should an agent's commission be reversed?
7. **Notification retries (FR-22, FR-23):** Should the 3 retries cover push and email as well as SMS, and how long should the delay between retries be?
