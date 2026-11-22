# Payments user stories: FR-10 to FR-18

Draft for Ahmed Hassan to review and explain before teammate review. Source: PayLink Student Brief, sections 2.2-2.7 and 3.2, pages 2-9. Priorities below match the brief. Examples use EGP and exact decimal arithmetic. Proposed choices A1-A6 in `payments-review.md` are not instructor-approved rules.

## FR-10 | Must
**As a** customer, **I want** a repeated payment request with the same idempotency key to return the original payment result, **so that** a slow network does not charge me twice.

- **Given** a payment request already exists for my account and key, **When** I repeat the same request, **Then** I receive that payment's reference and current result, with no new payment, hold, charge or biller payment call. [Hard case 1]
- **Given** two identical requests arrive together, **When** the key is claimed, **Then** only one request creates the payment and the other reads that same record.
- **Given** a key is reused with different payment details, **When** it is validated, **Then** the request is rejected as a key conflict without moving money. [Proposed safeguard A4]

## FR-11 | Must
**As a** customer, **I want** my payment to follow only its allowed state transitions, **so that** its status reliably describes what happened to my money.

- **Given** an Initiated payment, **When** checks pass and funds are held, **Then** it becomes FundsHeld; if checks fail or funds are insufficient, it becomes Rejected instead.
- **Given** FundsHeld, **When** its request is sent, **Then** it becomes SentToBiller.
- **Given** SentToBiller, **When** the biller confirms, refuses, or gives no definitive answer within the timeout, **Then** it becomes Completed, Failed, or Unknown respectively.
- **Given** Unknown, **When** a callback, status query or settlement establishes success, **Then** it becomes Completed; when a refusal or reconciliation establishes non-payment, it becomes Failed.
- **Given** Failed, **When** its hold has been released, **Then** it becomes Refunded.
- **Given** Completed, Rejected or Refunded, **When** another transition is requested, **Then** it is refused and recorded without another money movement. A settlement item contradicting Failed/Refunded is flagged for support, not silently completed. [Hard case 7]

## FR-12 | Must
**As a** customer, **I want** the full payment total reserved before contacting the biller and returned after confirmed failure, **so that** my wallet cannot overspend or lose money on an unsuccessful payment.

- **Given** a 350.00 bill and 2.50 fee with enough available funds, **When** payment proceeds, **Then** one atomic ledger operation moves 352.50 from available to held before the biller call; the wallet total is unchanged.
- **Given** the biller confirms success, **When** completion commits, **Then** the hold is consumed once and the principal and fee are recorded once in balanced ledger postings.
- **Given** AquaCo definitively refuses, **When** failure is processed, **Then** SentToBiller becomes Failed, the whole hold is released through reversing ledger postings, Failed becomes Refunded, and a failure notification with a clear reason is queued. [Hard case 3]
- **Given** two payments arrive together and funds cover only one, **When** they attempt to reserve funds, **Then** only one hold succeeds, the other payment is Rejected, and available balance never goes below zero. [Hard case 4]
- **Given** a payment is Unknown, **When** its timer fires, **Then** its funds remain held; a timeout alone never authorizes release.
- **Given** the same release is retried after a crash, **When** its unique release operation is found, **Then** the existing release is returned with no second credit.

## FR-13 | Must
**As a** customer, **I want** an uncertain payment checked again before money is returned, **so that** a slow biller does not cause a double payment or an incorrect refund.

- **Given** a live biller has not returned a definitive result within 10 seconds, **When** the timeout expires, **Then** SentToBiller becomes Unknown, funds stay held, and I see a processing message. A response taking 12 seconds therefore passes through Unknown. [Hard case 2]
- **Given** Unknown, **When** retry times of 1, 5 and 15 minutes are reached, **Then** at most three status re-queries use the original biller reference, not a fresh payment. [Timing anchor is proposed in A3]
- **Given** a re-query confirms or refuses, **When** that evidence is applied, **Then** the payment follows Unknown -> Completed or Unknown -> Failed -> Refunded exactly once, and remaining retries stop.
- **Given** all three re-queries remain inconclusive, **When** the last finishes, **Then** the payment stays Unknown with its hold and awaits reconciliation, with no automatic refund.

## FR-14 | Must
**As a** customer using TopUpNet, **I want** its asynchronous callback to update my payment once, **so that** delayed or duplicate callbacks do not duplicate charges.

- **Given** TopUpNet initially accepts the request without a final outcome, **When** it is recorded, **Then** the payment remains SentToBiller awaiting its callback; if no final answer arrives by 10 seconds it becomes Unknown with funds still held. There is no extra Pending state.
- **Given** SentToBiller or Unknown and a valid matching success callback, **When** the event is processed, **Then** the payment becomes Completed and its hold is captured once.
- **Given** that success was already applied, **When** TopUpNet sends it again, **Then** the duplicate is ignored and logged with no new capture, fee, commission or completion notification. [Hard case 6]
- **Given** a valid failure callback for SentToBiller or Unknown, **When** it is processed, **Then** the payment becomes Failed and its hold is released before Refunded.
- **Given** a callback cannot be matched to the original biller/reference, or contradicts a final result, **When** it arrives, **Then** no money or final state is changed and the event is recorded for investigation. [Callback verification contract: A5]

## FR-15 | Must
**As a** customer, **I want** electricity, water and mobile payments through one payment flow, **so that** I can use different providers without learning their protocols.

- **Given** ElectroCo, AquaCo and TopUpNet are configured, **When** I select one, **Then** an adapter translates between the shared payment interface and ElectroCo REST/JSON, AquaCo SOAP-style XML/HTTP, or TopUpNet REST/JSON with callbacks.
- **Given** AquaCo receives an amount above the bill, **When** it refuses with its error code, **Then** its adapter maps that to a clear failure reason and FR-12 releases the hold.
- **Given** one biller is unavailable, **When** another biller is used, **Then** the other integration can still process payments.
- **Given** a new biller is added, **When** its adapter and configuration are registered, **Then** existing payment, wallet and fee modules do not need changes and their regression tests still pass. [Hard case 8]
- **Given** NetCo is not implemented, **When** the minimum scope is reviewed, **Then** the three mandatory billers are supported and NetCo batch is explicitly optional, not claimed as delivered.

## FR-16 | Must
**As a** customer, **I want** the configured fee and total shown before I pay, **so that** I know exactly what will leave my wallet.

- **Given** an electricity or water payment outside a promotion, **When** its quote is calculated, **Then** its fee is 2.50; a 350.00 bill totals 352.50.
- **Given** mobile top-up outside a promotion, **When** its fee is calculated, **Then** it is the greater of 1.00 and 1.5% of the amount: 50.00 costs 1.00 in fees and 100.00 costs 1.50.
- **Given** internet pricing is quoted, **When** the amount is 200.00 or less, **Then** the fee is 2.00; when above 200.00, the fee is 4.00. This pricing rule is documented even if optional NetCo is not implemented.
- **Given** a configured promotion is active for the selected biller, **When** a quote is made, **Then** its service fee is 0.00; other billers retain their usual fees. Boundary timestamps follow A2 until clarified.
- **Given** a quote is accepted, **When** the hold is placed, **Then** the held total equals the accepted amount plus its fee; a changed quote requires renewed confirmation rather than silently charging more. [Proposed safeguard]
- **Given** any calculation or stored monetary value, **When** it is processed, **Then** exact decimal arithmetic is used, never floating point. Rounding of fractional piasters awaits A2.

## FR-17 | Should
**As an** agent, **I want** to pay a bill for a customer and earn the configured commission, **so that** I can provide the payment service and receive my share of its fee.

- **Given** an agent-assisted payment with a 2.50 service fee, **When** the payment becomes Completed, **Then** a commission of 1.00 (40% of 2.50) is credited once to the agent wallet with ledger and audit entries.
- **Given** the same completion event is replayed, **When** commission processing runs again, **Then** the unique commission entry prevents a second credit.
- **Given** a payment is Rejected, Unknown, Failed or Refunded, **When** commission eligibility is checked, **Then** no completion commission is credited.
- **Given** a promotion reduces the fee to 0.00, **When** payment completes, **Then** the commission is 0.00.
- **Given** agent-assisted payment uses the customer wallet in this draft, **When** it is attempted, **Then** the customer is identified and the same limits, checks and hold rules apply. Who authorizes that debit and which wallet funds agent payments remain open in A6.

## FR-18 | Must
**As a** customer, **I want** payments outside my single-payment or daily limits rejected with a clear reason, **so that** I understand why a payment cannot proceed.

- **Given** the configured single-payment range is 5.00 to 10,000.00 inclusive, **When** a limit-counted amount is below 5.00 or above 10,000.00, **Then** it is Rejected with the applicable limit reason before a biller call or hold.
- **Given** the daily limit is 5,000.00 for basic or 30,000.00 for verified accounts, **When** a new payment would exceed that limit, **Then** it is Rejected with a clear daily-limit reason and no hold or biller call.
- **Given** an amount exactly meets the single and remaining daily limits, **When** all other checks pass, **Then** limits alone do not reject it.
- **Given** simultaneous requests would together exceed the remaining daily allowance, **When** allowance and wallet reservations are made, **Then** the atomic check prevents the excess request from proceeding.
- **Given** a basic account has 4,900.00 counted today, **When** it requests another 100.00, **Then** it passes the daily check; a request for 100.01 fails under the provisional principal-only interpretation A1. It must still pass fee-inclusive wallet-funds checks.

## Hard-case coverage and ownership

| Brief 2.7 case | Coverage in this part | Related teammate work |
|---|---|---|
| 1 Duplicate app request | FR-10 | Wallet uniqueness and API tests |
| 2 12-second response | FR-13 | Biller timeout tests |
| 3 AquaCo refusal | FR-12, FR-15 | FR-22 failure SMS and push |
| 4 Concurrent wallet payments | FR-12, FR-18 | FR-5 ledger transactions |
| 5 SMS outage | Pay-bill diagram queues notifications after committing; completion is not rolled back | FR-22/23: SMS retries 3 times, then undelivered |
| 6 Duplicate callback | FR-14 | Completion-event deduplication |
| 7 Settlement contradicts Failed | FR-11 and refund diagram | FR-26 support discrepancy report |
| 8 New biller | FR-15 | Adapter registration and regression tests |

These are acceptance criteria and design obligations, not claims that automated tests or backend features already exist.
