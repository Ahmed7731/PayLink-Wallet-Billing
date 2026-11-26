# Payments review notes and study guide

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
| A1 | Section 2.6 does not say whether single/daily limits include fees, what daily window applies, or which payment states consume daily allowance. | Working choice D-05: count bill principal without the fee in the Africa/Cairo calendar day. Reserve allowance atomically with the hold; count FundsHeld, SentToBiller, Unknown and Completed. Failed releases the allowance; Rejected and Refunded do not count. Ask the instructor to confirm. |
| A2 | Exact decimal types are mandatory, but fractional-piaster rounding is not specified. Promotion endpoints and timezone also need a defined rule. | Working choice D-06: store EGP to two decimal places and round fees/commission half-up to two decimals. For mobile, round the 1.5% fee before applying the 1 EGP minimum. Promotions include both start and end dates in Africa/Cairo time, consistent with A-18. |
| A3 | The retry delays of 1, 5 and 15 minutes do not name the anchor. TopUpNet replies minutes later but the general live timeout is 10 seconds. | Working choice D-07: query 1, 5 and 15 minutes after entering Unknown. TopUpNet's accepted response remains SentToBiller until the general 10-second timeout, then becomes Unknown. A valid callback can resolve SentToBiller or Unknown. Ask the instructor whether TopUpNet has a different timeout. |
| A4 | Key scope, lifetime and different-payload reuse are not specified. The external biller's idempotency/query contract is also incomplete. | Working choice D-08: scope keys to a customer; same key and request fingerprint returns the original result; a different payload is rejected. Keep the key with the payment record for its lifetime and never reuse it. Use a stable biller reference for status queries. |
| A5 | Callback authentication, event identifiers, status-query contracts and settlement-file completeness are unspecified. | Working choice D-09: mock callbacks use HMAC-SHA-256, a unique event ID and a matching payment reference; ignore duplicate event IDs. Treat absence from a settlement file as non-payment only when the file is valid and complete for the biller and settlement period under its contract. Otherwise flag the mismatch and keep Unknown. |
| A6 | Agent funding/authorization is not explicit. FR-27 permits approved refunds of Completed payments, while section 2.5 declares Completed final. | Working choices D-10 and D-11: after customer authorization, an agent payment debits the customer's wallet, with commission credited after completion. A refund of a Completed payment is a separate support-approved request; keep the payment Completed, return the full total to the original wallet, and do not reverse commission. Ask the instructor to confirm the FR-27 treatment. |
