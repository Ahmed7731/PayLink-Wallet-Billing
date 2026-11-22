# Payments review notes and study guide

Status: AI-assisted draft for Ahmed Hassan's review. No implementation or automated test execution is claimed. Do not mark this as understood, approved, merged or submitted until Ahmed and a different teammate have reviewed it.

## What each story means, in plain words

| Story | What to be able to explain to the TA |
|---|---|
| FR-10 | The key identifies one payment attempt. Retrying the same request must look up the old payment, not debit again. A unique database constraint also handles requests arriving together. |
| FR-11 | A state is a promise about progress. Only the brief's listed arrows are allowed. Unknown means uncertainty, not failure. |
| FR-12 | A hold transfers money from spendable to reserved. Success consumes the hold; confirmed failure releases it. Database transactions prevent two requests spending the same money. |
| FR-13 | Ten seconds without a final result means Unknown. Ask about the old reference three times; do not create a new payment. If still uncertain, wait for reconciliation. |
| FR-14 | Accepted is not success. A callback can settle the payment later, but duplicate callbacks must have no financial effect. |
| FR-15 | An adapter hides each biller's protocol behind one interface. Payment Processing should not contain XML parsing or biller-specific field names. |
| FR-16 | A fee strategy selects fixed, percentage, tiered or promotional pricing. Always use decimal money. The customer approves the total before reservation. |
| FR-17 | Commission is 40% of the actual service fee, not 40% of the bill. It is earned only once, when payment completes. A zero fee means zero commission. |
| FR-18 | A payment must pass both the single-payment and daily limits, as well as the separate check that the wallet covers principal plus fee. Concurrent requests need an atomic daily-allowance check. |

## How to read the diagrams

- Read arrows from top to bottom. `alt` is a choice; `opt` is an optional event; `loop` repeats a status check. `ref` refers to the separate refund diagram. Boxes named DB group data owned by different modules for the local-transaction design, not a new module or permission for all modules to write each other's data.
- The pay-bill diagram starts with inquiry and a quote, then deduplicates the confirmed payment request. Only a successful atomic hold can reach the biller payment call. A failed inquiry never creates a payment hold.
- The hold commits before dispatch. A durable dispatch record/reference is a proposed crash-recovery safeguard. If a worker crashes near dispatch, recover using the same reference and query status; never blindly create another biller payment. A detailed dispatch worker is outside these Phase 1 sequence diagrams.
- The three outcomes are success, refusal and uncertainty. Unknown retains the hold. A retry query or callback races safely using expected-state checks and unique money-operation IDs.
- The refund diagram starts with proof of non-payment. Only the Failed branch continues into release. Timeout-only and already-final branches stop before release. Missing/inconsistent holds need investigation, not invented credits.
- An outbox means saving a future event in the same database transaction as the payment result. Delivery happens afterward. If the SMS service is down, payment/refund remains committed. This is a proposed implementation choice, not a technology mandated by the brief.

## Money example to rehearse

Start with available 500.00 and held 0.00. For a 350.00 bill plus a 2.50 fee:

1. Reserve: available becomes 147.50 and held becomes 352.50. Nothing has been spent yet.
2. Success: held becomes 0.00, principal payable is credited 350.00 and fee income 2.50. The customer's wallet now contains 147.50.
3. Confirmed failure instead: release all 352.50. Available returns to 500.00, held to 0.00. No fee income or agent commission is earned.
4. Timeout instead: available stays 147.50 and held stays 352.50 until the outcome is established.
5. If an agent earned commission on success, credit its wallet 1.00 with an offsetting commission-expense posting. Proposed accounting choice: retain gross fee income 2.50 and show 1.00 expense, not an extra debit to the customer. The team may choose equivalent balanced accounts.

Ledger balances are derived from postings. A reservation/release moves value between two wallet liabilities; it does not create money. Audit records explain who performed each movement, when and why.

## Ambiguities and proposed decisions, not approved facts

| ID | Gap in the brief | Draft treatment / question for the team or TA |
|---|---|---|
| A1 | Section 2.6 does not say whether single/daily limits include fees, what daily window applies, or which payment states consume daily allowance. | Examples provisionally use principal-only limits and a Cairo calendar day. Reserve daily allowance atomically while funds are held, including Unknown, so concurrent requests cannot bypass it. Rejected/Refunded attempts do not consume monetary allowance; Completed does. Confirm fee basis, timezone, day-boundary handling and release policy before implementation. |
| A2 | Exact decimal types are mandatory, but fractional-piaster rounding and promotion endpoints/timezone are not specified. | Propose two decimal places, half-up rounding once on each fee/commission, and promotion interval [start, end) in configured time. Boundary acceptance tests must be agreed before implementation. No fractional-piaster example is asserted as an official answer. |
| A3 | The retry delays of 1, 5 and 15 minutes do not name the anchor. TopUpNet replies minutes later but the general live timeout is 10 seconds. | Propose queries at 1, 5 and 15 minutes after entering Unknown, not cumulative waits. TopUpNet accepted stays SentToBiller until the timeout, then Unknown; final callback can resolve either state. Ask the TA whether TopUpNet has a different deadline. |
| A4 | Key scope, lifetime and different-payload reuse are not specified. The external biller's idempotency/query contract is also incomplete. | Propose customer-scoped keys, payload fingerprints and conflict rejection. Agree key retention and stable biller references. Exactly-once local money changes do not by themselves prove the remote biller processed a request once. Mock contracts need idempotent references/status inquiry. |
| A5 | Callback authentication, event identifiers, status-query contracts and settlement-file completeness are unspecified. | Require verification and matching reference before applying outcomes. Decide signing/authentication in the mock contract. Absence from one incomplete settlement file is not enough to refund; reconciliation must establish non-payment for the relevant closed settlement window. |
| A6 | Agent funding/authorization is not explicit. FR-27 permits approved refunds of Completed payments, while section 2.5 declares Completed final. | Agent stories provisionally use the identified customer's wallet, subject to a defined authorization flow. Ask which wallet actually pays. Keep optional Completed-payment refunds separate and ask whether to use a linked refund entity or revise the state model. Never add Completed -> Refunded to the required failed-payment diagram. |

## Before this becomes a Phase 1 submission

- Ahmed reads the nine stories and explains the hold/Unknown/refund example without reading this page.
- Resolve A1-A6 with the team/TA; put agreed answers into the shared ambiguities file rather than presenting these proposals as approved.
- Reconcile participant/entity names with the teammate's class, ER and state diagrams. Those diagrams were not present in the scaffold, so exact shared naming remains unverified.
- A different teammate reviews the branch before any merge. No PR or merge was made by this task.
- Merge these stories into `docs/requirements.md` and the reviewed personal log into `docs/prompt-log.md`. These part files alone are not the full requirements pack.
- The brief requires at least five Phase 1 prompt-log entries, including two genuine wrong-first-answer improvements. This draft does not invent that history. Collect real prompt/answer revisions and Ahmed's own verdicts before submission.
- The full team still owns the PDF report, remaining diagrams/stories/NFRs, Docker/CI checks and `phase-1` tag. None is claimed complete here.
- The brief's official Phase 1 deadline is Wednesday 25 November 2026. Repository issue weekday/date combinations disagree with the calendar; a voice-note internal target of Tuesday 24 November is earlier, not a replacement official deadline.
