# PayLink Requirements Pack (Phase 1)

This file collects the requirements pack of the PayLink year work project. The source files are in `docs/parts/` and the diagrams are in `docs/design/`.

## Team

| Member | Role in Phase 1 | Main files |
|---|---|---|
| Ahmed Mansour | Quality and DevOps lead | Repository, Docker, CI, class diagram, ER diagram, payment state diagram, non-functional requirements, final merge, PDF |
| Mahmoud Sultan | Requirements and product lead | Problem summary, stakeholders, stories FR-1 to FR-9, ambiguities and decisions |
| Ahmed Hassan | Payments lead | Stories FR-10 to FR-18, sequence diagrams (pay a bill, refund a failed payment) |
| Mark Emad | Use-Case and Support lead | Stories FR-19 to FR-28, use cases, use-case diagram |

## Contents

- Part A: Problem summary and stakeholders
- Part B: User stories (28 stories, FR-1 to FR-28)
- Part C: Non-functional requirements (8, measurable)
- Part D: Ambiguities, questions and decisions

## Part A: Problem summary and stakeholders

### 1. Problem summary

PayLink is a bill-payment and digital-wallet backend for customers in Egypt. It allows customers to pay utility and service bills—electricity, water, mobile top-up, and internet—from money held in their PayLink wallets. Customers may use the mobile application or receive assistance from an agent operating a PayLink terminal.

The system connects customers and agents to external billers. Each biller may use a different integration method: ElectroCo uses REST/JSON, AquaCo uses SOAP-style XML over HTTP, TopUpNet uses an asynchronous REST/JSON flow, and NetCo uses a daily CSV batch process (NetCo is optional for the required first implementation).

A typical payment starts when a customer selects a biller and provides the required account identifier, such as a meter number or phone number. PayLink performs a bill inquiry when supported, calculates the applicable service fee, and displays the bill amount, fee, and total before payment. Before contacting the biller, the system checks applicable account and payment rules and reserves the required wallet funds. It then sends the payment to the biller and handles the response. A confirmed payment is completed; a refused payment fails and its held funds are released; a timeout becomes **Unknown** until later confirmation or reconciliation establishes the outcome.

PayLink must protect customers and the business from incorrect money movements. It therefore records wallet movements in a ledger, avoids duplicate charges when a request is repeated, applies payment limits and fee rules, records auditable actions, and supports notifications and operational follow-up. The system must also be extensible: adding or changing a biller should be isolated to its integration rather than requiring unrelated modules to change.

**In short:** PayLink provides a reliable way to pay bills from a wallet while keeping payment state, wallet funds, biller communication, fees, and records consistent—even when an external biller or notification provider fails.

### 2. Problem, goals, and scope

#### 2.1 Problem being solved

- Customers need a convenient way to pay bills without visiting each service provider.
- Billers need payments to be delivered and recorded correctly.
- PayLink must avoid double charging, negative wallet balances, and returning money before it is known that a biller did not receive a payment.
- Operations/support staff need traceable payment history and records to investigate problems.

#### 2.2 Main system goals

1. Allow customers to register, hold wallet funds, top up, inquire about bills, and pay bills.
2. Apply the correct verification limits, payment limits, service fees, and applicable promotions.
3. Record every money movement through ledger entries rather than directly overwriting a balance.
4. Handle successful, failed, delayed, and uncertain biller responses safely.
5. Support different biller protocols behind a consistent integration boundary.
6. Provide useful notifications, audit records, and operational visibility.

#### 2.3 Scope boundaries

**In scope for the project:** wallet and account operations, biller catalog, bill inquiry, bill payment, fees, biller integrations, payment states, notifications, auditability, and the other modules and quality requirements in the student brief.

**Explicitly optional or later/evolution scope:** NetCo batch integration is optional; Fraud Checks and Reconciliation are marked as extra modules in the module list, although related functional requirements are still listed in the brief. The final phase also includes the ElectroCo API v2 change and architecture evolution described in the brief.

This summary does not assume a production banking/card processor, real SMS provider, or real biller credentials. The brief describes mock billers and simulated card top-up for the project.

### 3. Stakeholders

| Stakeholder | Type | Interest / responsibility | Main interaction with PayLink |
|---|---|---|---|
| Customer | Primary external user | Wants to register, manage wallet funds, view bills, and pay accurately | Registers, views available/held balance and history, tops up, performs bill inquiry, pays bills, receives notifications |
| Agent | External user / channel partner | Helps a customer pay through an agent terminal and may earn commission | Accepts agent-cash top-up and/or initiates a payment on behalf of a customer; receives commission when applicable |
| Administrator (Admin) | Internal privileged user | Maintains billers, services, and configurable business values | Adds, edits, or disables billers/services; manages permitted configuration |
| Support employee | Internal operational user | Investigates payment issues and assists with account/payment operations | Searches payment references and views payment history; may block/unblock accounts where authorized |
| Biller / utility provider | External system | Receives payments and provides bill/payment outcomes | ElectroCo, AquaCo, and TopUpNet integrations; NetCo batch integration is optional |
| Notification provider(s) | External system/service | Delivers customer communications | Sends SMS, email, or push notifications; delivery may fail and require retries |
| PayLink operations / management | Business stakeholder | Needs reliable service, correct money handling, operational reporting, and extensibility | Uses system outcomes and reports to monitor the service and make business decisions |
| Regulatory / oversight parties | Indirect stakeholder | Have an interest in correct handling of customer money and reliable records | May scrutinize the company's handling of customer funds and records; no direct system use case is specified in the brief |

#### 3.1 Important external systems

- **ElectroCo:** electricity biller; REST/JSON; inquiry by meter number; payment is confirmed immediately under the stated mock contract.
- **AquaCo:** water biller; SOAP-style XML over HTTP; slower response and different field names/error codes.
- **TopUpNet:** mobile top-up biller; REST/JSON; initially responds `accepted`, then sends a later callback with `success` or `failed`.
- **NetCo:** internet biller; daily CSV batch process; optional.
- **Notification services:** SMS, email, and push delivery services. The brief requires handling notification failures and retries.

#### 3.2 Stakeholder/permission caution

The brief identifies the roles and some of their actions, but it does not fully define the authentication mechanism, detailed role-permission matrix, or approval workflow. Those details are recorded as open questions in `ambiguities.md` rather than silently assumed here.

### 4. Confirmed business facts relevant to requirements

The following are stated in the student brief and should be treated as fixed project constraints unless the instructor issues a clarification:

| Item | Confirmed rule |
|---|---|
| Basic daily payment limit | 5,000 EGP |
| Verified daily payment limit | 30,000 EGP |
| Single payment range | Minimum 5 EGP; maximum 10,000 EGP |
| Electricity and water fee | Fixed 2.50 EGP |
| Mobile top-up fee | 1.5% of amount, minimum 1 EGP |
| Internet fee | 2 EGP up to 200 EGP; 4 EGP above 200 EGP |
| Promotion | Fee becomes 0 for one chosen biller during configurable start/end dates |
| Agent commission | 40% of service fee, credited to agent wallet when payment completes |
| Money representation | Exact decimal types; never floating point |
| Ledger | Every money movement is recorded; balances are computed from ledger entries |
| Biller timeout | 10 seconds for live billers; payment becomes Unknown after timeout |
| Unknown payment retries | Re-query after 1, 5, and 15 minutes, up to 3 times, then wait for reconciliation |
| Notification retry | Failed SMS/email is retried 3 times, then marked undelivered |

## Part B: User stories

There is one user story for each functional requirement of the brief, **28 stories in total**: 19 Must, 7 Should and 2 Could. Every story has acceptance criteria in Given/When/Then form. Stories are written by module group:

| ID | Requirement | Priority | Stories file |
|---|---|---|---|
| FR-1 | Register with a basic verification level | Must | `docs/parts/stories-1-9.md` |
| FR-2 | Upgrade to verified, which raises limits | Should | `docs/parts/stories-1-9.md` |
| FR-3 | View wallet balance (available and held) and history | Must | `docs/parts/stories-1-9.md` |
| FR-4 | Top up the wallet (simulated card or agent cash) | Must | `docs/parts/stories-1-9.md` |
| FR-5 | Every balance change creates a ledger entry | Must | `docs/parts/stories-1-9.md` |
| FR-6 | Admin adds, edits and disables billers and services | Must | `docs/parts/stories-1-9.md` |
| FR-7 | See billers and the input fields each requires | Must | `docs/parts/stories-1-9.md` |
| FR-8 | Bill inquiry with amount, fee and total | Must | `docs/parts/stories-1-9.md` |
| FR-9 | Pay a bill from the wallet | Must | `docs/parts/stories-1-9.md` |
| FR-10 | Repeated request with the same idempotency key | Must | `docs/parts/stories-10-18.md` |
| FR-11 | Payment follows the life cycle of section 2.5 | Must | `docs/parts/stories-10-18.md` |
| FR-12 | Funds held before the biller is called, released on failure | Must | `docs/parts/stories-10-18.md` |
| FR-13 | Timeout becomes Unknown and is re-queried | Must | `docs/parts/stories-10-18.md` |
| FR-14 | TopUpNet callbacks, duplicates ignored | Must | `docs/parts/stories-10-18.md` |
| FR-15 | At least 3 billers with different formats | Must | `docs/parts/stories-10-18.md` |
| FR-16 | Fees follow section 2.6, including the promotion | Must | `docs/parts/stories-10-18.md` |
| FR-17 | Agent pays for a customer and earns commission | Should | `docs/parts/stories-10-18.md` |
| FR-18 | Single-payment and daily limits | Must | `docs/parts/stories-10-18.md` |
| FR-19 | More than 5 payments in 60 seconds blocks the account | Should | `docs/parts/stories-19-28.md` |
| FR-20 | Support searches a payment by reference | Must | `docs/parts/stories-19-28.md` |
| FR-21 | Support blocks and unblocks an account | Should | `docs/parts/stories-19-28.md` |
| FR-22 | SMS and push message on completion and failure | Must | `docs/parts/stories-19-28.md` |
| FR-23 | Failed notifications retried 3 times, then undelivered | Should | `docs/parts/stories-19-28.md` |
| FR-24 | Admin edits fee and limit values without redeploying | Should | `docs/parts/stories-19-28.md` |
| FR-25 | Audit log of every money movement and admin action | Must | `docs/parts/stories-19-28.md` |
| FR-26 | Daily reconciliation report from a settlement file | Should | `docs/parts/stories-19-28.md` |
| FR-27 | Refund of a completed payment, approved by support | Could | `docs/parts/stories-19-28.md` |
| FR-28 | Admin views daily totals | Could | `docs/parts/stories-19-28.md` |

### Stories FR-1 to FR-9

| ID | Story | Priority | Module |
|---|---|---|---|
| FR-1 | Register with a basic verification level | Must | Accounts and Wallet |
| FR-2 | Upgrade to verified, which raises limits | Should | Accounts and Wallet |
| FR-3 | View balance (available and held) and history | Must | Accounts and Wallet |
| FR-4 | Top up the wallet (simulated card or agent cash) | Must | Accounts and Wallet |
| FR-5 | Every balance change is a ledger entry | Must | Accounts and Wallet |
| FR-6 | Add, edit and disable billers and services | Must | Biller Catalog |
| FR-7 | See billers and the input fields each requires | Must | Biller Catalog |
| FR-8 | Run a bill inquiry and see amount, fee and total | Must | Payment Processing |
| FR-9 | Pay a bill from the wallet | Must | Payment Processing |

---

#### FR-1

```
FR-1 | Priority: Must
As a new customer, I want to register an account, so that I can use a wallet and pay my bills.

Scenario 1: successful registration
Given I have no PayLink account and the phone number 01000000001 is not in use
When I register with my name, that phone number and a password
Then an account is created with verification level "Basic"
And I get a wallet with available balance 0.00 EGP and held balance 0.00 EGP

Scenario 2: phone number already registered
Given an account already exists for the phone number 01000000001
When I try to register again with the same phone number
Then the registration is rejected with the reason "phone number already registered"
And no second account is created

Scenario 3: missing information
Given I leave out my name, my phone number or my password
When I submit the registration
Then the registration is rejected with a message that names the missing field
And no account or wallet is created
```

Notes: registration fields and wallet creation follow A-01, A-02 and A-05. The basic daily limit is 5,000 EGP.

#### FR-2

```
FR-2 | Priority: Should
As a basic customer, I want to be upgraded to a verified customer, so that my daily payment limit rises from 5,000 EGP to 30,000 EGP.

Scenario 1: upgrade approved
Given I am a basic customer and I have submitted a verification request (simulated, no real documents)
When an admin approves my request
Then my verification level becomes "Verified"
And my daily payment limit is 30,000 EGP, read from configuration
And the upgrade is written to the audit log with who approved it and when

Scenario 2: the higher limit applies at once
Given I am a basic customer and I have already paid 4,900 EGP today
When I am upgraded to "Verified" and then pay a bill of 500 EGP
Then the payment is not rejected for the daily limit

Scenario 3: no approval, no upgrade
Given I submitted a verification request that no admin has approved
When I pay bills
Then my level is still "Basic" and the 5,000 EGP daily limit applies
```

Notes: the verification process follows A-04. The priority is Should, not Must.

#### FR-3

```
FR-3 | Priority: Must
As a customer, I want to see my wallet balance (available and held) and my transaction history, so that I always know how much money I have and where it went.

Scenario 1: balance while a payment is in progress
Given I topped up 1,000.00 EGP and a payment of 352.50 EGP is on hold
When I open my wallet
Then I see available balance 647.50 EGP and held balance 352.50 EGP

Scenario 2: transaction history
Given my wallet has several ledger entries
When I open my transaction history
Then I see the entries newest first, each with date, type, amount and reference
And the list is paged so that long histories stay fast

Scenario 3: empty history
Given I have just registered and have no ledger entries
When I open my transaction history
Then I see an empty list and no entries of other customers

Scenario 4: other customers' data
Given another customer has a wallet
When I ask for that customer's balance or history
Then the request is refused and nothing is shown
```

Notes: history content follows A-11 and access rules follow A-23.

#### FR-4

```
FR-4 | Priority: Must
As a customer, I want to top up my wallet by simulated card or by agent cash, so that I have money to pay bills.

Scenario 1: card top-up
Given my available balance is 0.00 EGP
When I top up 500.00 EGP with a valid simulated test card
Then a ledger entry TOPUP +500.00 EGP is created for my wallet
And my available balance becomes 500.00 EGP

Scenario 2: card declined
Given the simulated card gateway declines my card
When I try to top up 500.00 EGP
Then my balance does not change and no ledger entry is created
And I see a clear reason for the decline

Scenario 3: agent cash top-up
Given I hand 200.00 EGP in cash to an agent
When the agent records the cash top-up for my wallet
Then a ledger entry TOPUP +200.00 EGP is created for my wallet
And the entry shows which agent made it

Scenario 4: invalid amount
Given I am logged in
When I try to top up 0.00 EGP or a negative amount
Then the top-up is rejected with the reason "invalid amount"
And no ledger entry is created
```

Notes: the simulated card and the agent record follow A-06 and A-07. The brief gives no top-up maximum, so none is invented (A-08).

#### FR-5

```
FR-5 | Priority: Must
As a PayLink finance officer, I want every balance change to create a ledger entry and every balance to be computed from the ledger, so that any balance can be explained and nobody can overwrite it.

Scenario 1: balance computed from entries
Given a wallet has the ledger entries TOPUP +1,000.00 EGP and HOLD 352.50 EGP
When the balance is requested
Then available is 647.50 EGP and held is 352.50 EGP, calculated from those entries
And no stored balance value is edited directly

Scenario 2: entries and money move together
Given an operation changes a wallet (top-up, hold, release, charge or refund)
When the operation runs
Then all its ledger entries are written in one database transaction
And if the transaction fails, no entry is written and the balance is unchanged

Scenario 3: entries cannot be changed
Given a ledger entry exists
When anyone tries to edit or delete it
Then the change is refused
And a mistake can only be corrected by a new reversing entry

Scenario 4: no money moved, no success entry
Given a top-up or payment is rejected and no money moves
When the operation ends
Then no successful money-movement entry is created
```

Notes: entry types and the transaction rule follow A-09 and A-10.

#### FR-6

```
FR-6 | Priority: Must
As an admin, I want to add, edit and disable billers and services, so that PayLink can change what customers can pay without changing the code.

Scenario 1: add a biller and service
Given I am logged in as an admin
When I add the biller "ElectroCo" with the service "Electricity", the required field "meter number", minimum 5.00 EGP and maximum 10,000.00 EGP
Then the service is saved as active and appears in the catalog
And the action is written to the audit log (who, when, what)

Scenario 2: edit a service
Given the service "Electricity" exists
When I change its maximum amount
Then payments created after the change use the new maximum
And the action is written to the audit log

Scenario 3: disable a biller
Given the biller "AquaCo" is active
When I disable it
Then customers no longer see it, and new inquiries and payments for it are refused with the reason "service not available"
And payments already in progress continue to their final state
And the action is written to the audit log

Scenario 4: only admins can do this
Given I am logged in as a customer
When I try to add, edit or disable a biller
Then the request is refused
```

Notes: disabling follows A-13. The audit log story itself is FR-25.

#### FR-7

```
FR-7 | Priority: Must
As a customer, I want to see the list of billers and the input fields each one requires, so that I know what to enter before I pay.

Scenario 1: list of active billers
Given ElectroCo, AquaCo and TopUpNet are active and another biller is disabled
When I open the biller list
Then I see only the three active billers, grouped by service (electricity, water, mobile top-up)

Scenario 2: required fields and amount range
Given I choose a service, for example electricity or mobile top-up
When the app asks for the details of that service
Then I get exactly the fields that service requires, for example "meter number" for electricity and "phone number" for mobile top-up, each with a label and format
And I get the minimum and maximum amount for that service

Scenario 3: different billers, different fields
Given two services require different fields
When I open each of them
Then each shows its own configured fields and not a shared fixed form
```

Notes: field definitions are stored in configuration (A-12).

#### FR-8

```
FR-8 | Priority: Must
As a customer, I want to run a bill inquiry and see the bill amount, the service fee and the total before I pay, so that I know exactly what I will be charged.

Scenario 1: electricity bill
Given ElectroCo reports 350.00 EGP due for my meter number
When I run the inquiry
Then I see bill 350.00 EGP, fee 2.50 EGP and total 352.50 EGP
And no money moves: my balances do not change and no hold is created

Scenario 2: mobile top-up
Given I choose a TopUpNet top-up of 100.00 EGP
When I run the inquiry
Then I see amount 100.00 EGP, fee 1.50 EGP (1.5% with a minimum of 1 EGP) and total 101.50 EGP

Scenario 3: promotion period
Given a promotion with fee 0 is active for ElectroCo
When I run an electricity inquiry
Then the fee shown is 0.00 EGP and the total equals the bill amount

Scenario 4: biller problem
Given the meter number does not exist at the biller, or the biller cannot be reached
When I run the inquiry
Then I see a clear reason
And no payment can be started from this inquiry
```

Notes: NetCo has no live inquiry and is not covered (A-15). TopUpNet amounts are entered by the customer (A-16). Rounding follows A-17 and promotion dates follow A-18.

#### FR-9

```
FR-9 | Priority: Must
As a customer, I want to pay a bill from my wallet, so that I do not have to queue at the biller's office.

Scenario 1: successful payment
Given my available balance is 1,000.00 EGP and my inquiry showed a total of 352.50 EGP
When I confirm the payment
Then 352.50 EGP is moved to held (available 647.50 EGP, held 352.50 EGP) before the biller is called
And when the biller confirms, the payment is Completed and I receive a payment reference

Scenario 2: not enough money
Given my available balance is 300.00 EGP and the total is 352.50 EGP
When I confirm the payment
Then the payment is Rejected with the reason "insufficient funds"
And no money is held and the biller is not called

Scenario 3: the quote is no longer valid
Given the bill amount at the biller changed after my inquiry, or my inquiry expired
When I confirm the payment
Then the payment is not sent to the biller
And I am asked to run the inquiry again
```

Notes: the wallet is charged the total, bill plus fee (confirmed in the brief's walkthrough). Repeated requests are FR-10, the life cycle is FR-11, holds and releases on failure are FR-12, and timeouts (Unknown) are FR-13; these are covered by the stories FR-10 to FR-13. Inquiry validity follows A-14.

### Stories FR-10 to FR-18

#### FR-10 | Must
**As a** customer, **I want** a repeated payment request with the same idempotency key to return the original payment result, **so that** a slow network does not charge me twice.

- **Given** a payment request already exists for my account and key, **When** I repeat the same request, **Then** I receive that payment's reference and current result, with no new payment, hold, charge or biller payment call. [Hard case 1]
- **Given** two identical requests arrive together, **When** the key is claimed, **Then** only one request creates the payment and the other reads that same record.
- **Given** a key is reused with different payment details, **When** it is validated, **Then** the request is rejected as a key conflict without moving money. [Proposed safeguard A4]

#### FR-11 | Must
**As a** customer, **I want** my payment to follow only its allowed state transitions, **so that** its status reliably describes what happened to my money.

- **Given** an Initiated payment, **When** checks pass and funds are held, **Then** it becomes FundsHeld; if checks fail or funds are insufficient, it becomes Rejected instead.
- **Given** FundsHeld, **When** its request is sent, **Then** it becomes SentToBiller.
- **Given** SentToBiller, **When** the biller confirms, refuses, or gives no definitive answer within the timeout, **Then** it becomes Completed, Failed, or Unknown respectively.
- **Given** Unknown, **When** a callback, status query or settlement establishes success, **Then** it becomes Completed; when a refusal or reconciliation establishes non-payment, it becomes Failed.
- **Given** Failed, **When** its hold has been released, **Then** it becomes Refunded.
- **Given** Completed, Rejected or Refunded, **When** another transition is requested, **Then** it is refused and recorded without another money movement. A settlement item contradicting Failed/Refunded is flagged for support, not silently completed. [Hard case 7]

#### FR-12 | Must
**As a** customer, **I want** the full payment total reserved before contacting the biller and returned after confirmed failure, **so that** my wallet cannot overspend or lose money on an unsuccessful payment.

- **Given** a 350.00 bill and 2.50 fee with enough available funds, **When** payment proceeds, **Then** one atomic ledger operation moves 352.50 from available to held before the biller call; the wallet total is unchanged.
- **Given** the biller confirms success, **When** completion commits, **Then** the hold is consumed once and the principal and fee are recorded once in balanced ledger postings.
- **Given** AquaCo definitively refuses, **When** failure is processed, **Then** SentToBiller becomes Failed, the whole hold is released through reversing ledger postings, Failed becomes Refunded, and a failure notification with a clear reason is queued. [Hard case 3]
- **Given** two payments arrive together and funds cover only one, **When** they attempt to reserve funds, **Then** only one hold succeeds, the other payment is Rejected, and available balance never goes below zero. [Hard case 4]
- **Given** a payment is Unknown, **When** its timer fires, **Then** its funds remain held; a timeout alone never authorizes release.
- **Given** the same release is retried after a crash, **When** its unique release operation is found, **Then** the existing release is returned with no second credit.

#### FR-13 | Must
**As a** customer, **I want** an uncertain payment checked again before money is returned, **so that** a slow biller does not cause a double payment or an incorrect refund.

- **Given** a live biller has not returned a definitive result within 10 seconds, **When** the timeout expires, **Then** SentToBiller becomes Unknown, funds stay held, and I see a processing message. A response taking 12 seconds therefore passes through Unknown. [Hard case 2]
- **Given** Unknown, **When** retry times of 1, 5 and 15 minutes are reached, **Then** at most three status re-queries use the original biller reference, not a fresh payment. [Timing anchor is proposed in A3]
- **Given** a re-query confirms or refuses, **When** that evidence is applied, **Then** the payment follows Unknown -> Completed or Unknown -> Failed -> Refunded exactly once, and remaining retries stop.
- **Given** all three re-queries remain inconclusive, **When** the last finishes, **Then** the payment stays Unknown with its hold and awaits reconciliation, with no automatic refund.

#### FR-14 | Must
**As a** customer using TopUpNet, **I want** its asynchronous callback to update my payment once, **so that** delayed or duplicate callbacks do not duplicate charges.

- **Given** TopUpNet initially accepts the request without a final outcome, **When** it is recorded, **Then** the payment remains SentToBiller awaiting its callback; if no final answer arrives by 10 seconds it becomes Unknown with funds still held. There is no extra Pending state.
- **Given** SentToBiller or Unknown and a valid matching success callback, **When** the event is processed, **Then** the payment becomes Completed and its hold is captured once.
- **Given** that success was already applied, **When** TopUpNet sends it again, **Then** the duplicate is ignored and logged with no new capture, fee, commission or completion notification. [Hard case 6]
- **Given** a valid failure callback for SentToBiller or Unknown, **When** it is processed, **Then** the payment becomes Failed and its hold is released before Refunded.
- **Given** a callback cannot be matched to the original biller/reference, or contradicts a final result, **When** it arrives, **Then** no money or final state is changed and the event is recorded for investigation. [Callback verification contract: A5]

#### FR-15 | Must
**As a** customer, **I want** electricity, water and mobile payments through one payment flow, **so that** I can use different providers without learning their protocols.

- **Given** ElectroCo, AquaCo and TopUpNet are configured, **When** I select one, **Then** an adapter translates between the shared payment interface and ElectroCo REST/JSON, AquaCo SOAP-style XML/HTTP, or TopUpNet REST/JSON with callbacks.
- **Given** AquaCo receives an amount above the bill, **When** it refuses with its error code, **Then** its adapter maps that to a clear failure reason and FR-12 releases the hold.
- **Given** one biller is unavailable, **When** another biller is used, **Then** the other integration can still process payments.
- **Given** a new biller is added, **When** its adapter and configuration are registered, **Then** existing payment, wallet and fee modules do not need changes and their regression tests still pass. [Hard case 8]
- **Given** NetCo is not implemented, **When** the minimum scope is reviewed, **Then** the three mandatory billers are supported and NetCo batch is explicitly optional, not claimed as delivered.

#### FR-16 | Must
**As a** customer, **I want** the configured fee and total shown before I pay, **so that** I know exactly what will leave my wallet.

- **Given** an electricity or water payment outside a promotion, **When** its quote is calculated, **Then** its fee is 2.50; a 350.00 bill totals 352.50.
- **Given** mobile top-up outside a promotion, **When** its fee is calculated, **Then** it is the greater of 1.00 and 1.5% of the amount: 50.00 costs 1.00 in fees and 100.00 costs 1.50.
- **Given** internet pricing is quoted, **When** the amount is 200.00 or less, **Then** the fee is 2.00; when above 200.00, the fee is 4.00. This pricing rule is documented even if optional NetCo is not implemented.
- **Given** a configured promotion is active for the selected biller, **When** a quote is made, **Then** its service fee is 0.00; other billers retain their usual fees. Boundary timestamps follow A2 until clarified.
- **Given** a quote is accepted, **When** the hold is placed, **Then** the held total equals the accepted amount plus its fee; a changed quote requires renewed confirmation rather than silently charging more. [Proposed safeguard]
- **Given** any calculation or stored monetary value, **When** it is processed, **Then** exact decimal arithmetic is used, never floating point. Rounding of fractional piasters awaits A2.

#### FR-17 | Should
**As an** agent, **I want** to pay a bill for a customer and earn the configured commission, **so that** I can provide the payment service and receive my share of its fee.

- **Given** an agent-assisted payment with a 2.50 service fee, **When** the payment becomes Completed, **Then** a commission of 1.00 (40% of 2.50) is credited once to the agent wallet with ledger and audit entries.
- **Given** the same completion event is replayed, **When** commission processing runs again, **Then** the unique commission entry prevents a second credit.
- **Given** a payment is Rejected, Unknown, Failed or Refunded, **When** commission eligibility is checked, **Then** no completion commission is credited.
- **Given** a promotion reduces the fee to 0.00, **When** payment completes, **Then** the commission is 0.00.
- **Given** agent-assisted payment uses the customer wallet in this draft, **When** it is attempted, **Then** the customer is identified and the same limits, checks and hold rules apply. Who authorizes that debit and which wallet funds agent payments remain open in A6.

#### FR-18 | Must
**As a** customer, **I want** payments outside my single-payment or daily limits rejected with a clear reason, **so that** I understand why a payment cannot proceed.

- **Given** the configured single-payment range is 5.00 to 10,000.00 inclusive, **When** a limit-counted amount is below 5.00 or above 10,000.00, **Then** it is Rejected with the applicable limit reason before a biller call or hold.
- **Given** the daily limit is 5,000.00 for basic or 30,000.00 for verified accounts, **When** a new payment would exceed that limit, **Then** it is Rejected with a clear daily-limit reason and no hold or biller call.
- **Given** an amount exactly meets the single and remaining daily limits, **When** all other checks pass, **Then** limits alone do not reject it.
- **Given** simultaneous requests would together exceed the remaining daily allowance, **When** allowance and wallet reservations are made, **Then** the atomic check prevents the excess request from proceeding.
- **Given** a basic account has 4,900.00 counted today, **When** it requests another 100.00, **Then** it passes the daily check; a request for 100.01 fails under the provisional principal-only interpretation A1. It must still pass fee-inclusive wallet-funds checks.

#### Hard-case coverage and ownership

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

### Stories FR-19 to FR-28

#### FR-19: Velocity block

**Priority:** Should

**Story:** As the system owner, I want an account that makes more than 5 payments in 60 seconds to be blocked for 10 minutes, so that stolen or scripted accounts cannot drain a wallet quickly.

**Acceptance criteria**

1. **Given** an account has started 5 payments in the last 60 seconds, **when** it starts a 6th payment, **then** the payment is `Rejected`, no money is held, the reason says "too many payments", and the account is blocked for 10 minutes.
2. **Given** an account is blocked by the velocity rule, **when** it starts any payment during the 10 minutes, **then** the payment is `Rejected` with the reason "account temporarily blocked".
3. **Given** the 10 minutes have passed, **when** the account starts a payment, **then** the velocity block no longer applies and the payment can move to `FundsHeld` if the other checks pass.

**Notes:** The numbers 5, 60 seconds and 10 minutes are read from configuration. The check runs before money is held (section 2.2, step 4).

---

#### FR-20: Support searches a payment

**Priority:** Must

**Story:** As a support employee, I want to search a payment by its reference and see its full history, so that I can explain to a customer what happened to their money.

**Acceptance criteria**

1. **Given** a payment exists, **when** support searches by its reference, **then** the system shows that payment with its biller, amount, fee, total and current state.
2. **Given** the payment has changed state several times, **when** support opens it, **then** the system lists every state change in order with its time (for example Initiated, FundsHeld, SentToBiller, Unknown, Completed) and every ledger entry linked to the payment (hold, charge, release, refund).
3. **Given** no payment has that reference, **when** support searches for it, **then** the system shows "payment not found" and no data.

**Notes:** The search is read-only and changes no balance.

---

#### FR-21: Support blocks and unblocks an account

**Priority:** Should

**Story:** As a support employee, I want to block and unblock an account, so that I can stop a suspected fraud case and restore the customer once it is checked.

**Acceptance criteria**

1. **Given** an active account, **when** support blocks it and gives a reason, **then** the account is marked blocked and any new payment from it is `Rejected` with the reason "account blocked".
2. **Given** a blocked account, **when** support unblocks it, **then** the account is active again and its next payment passes the blocked-account check.
3. **Given** support blocks or unblocks an account, **when** the action is saved, **then** an audit record stores who did it, when, and why. The action creates no ledger entry, so the balance does not change.

**Notes:** The blocked-account check is part of the fraud checks in section 2.2, step 4.

---

#### FR-22: SMS and push on completion and failure

**Priority:** Must

**Story:** As a customer, I want an SMS and a push message when my payment completes or fails, so that I know the result without opening the app.

**Acceptance criteria**

1. **Given** a payment becomes `Completed`, **when** the state change is saved, **then** the customer receives an SMS and a push message showing the amount and the total.
2. **Given** a payment becomes `Failed`, **when** the state change is saved, **then** the customer receives an SMS and a push message that give a clear reason (for example the biller's refusal).
3. **Given** the SMS provider is down, **when** a payment completes, **then** the payment stays `Completed`, the money is not affected, and the unsent message is handled by FR-23.

**Notes:** No final message is sent while a payment is `Unknown`, because the result is not known yet.

---

#### FR-23: Failed notifications are retried

**Priority:** Should

**Story:** As a customer, I want a failed notification to be sent again, so that a short outage does not make me miss the result of my payment.

**Acceptance criteria**

1. **Given** a notification fails to send, **when** the system handles the failure, **then** it retries the same message up to 3 times.
2. **Given** a retry works, **when** the message is delivered, **then** it is marked delivered and no more retries are made.
3. **Given** all 3 retries fail, **when** the last retry ends, **then** the message is marked `undelivered`, the failure is logged, and the payment state does not change.

**Notes:** The retry count (3) is read from configuration.

---

#### FR-24: Admin edits fees and limits without redeploying

**Priority:** Should

**Story:** As an admin, I want to edit fee and limit values without redeploying the system, so that I can follow business changes (for example a promotion) quickly and safely.

**Acceptance criteria**

1. **Given** an admin is logged in, **when** they change an editable value (see A-31), **then** the new value is saved as an exact decimal or date and is used by the next payment, with no restart or redeploy.
2. **Given** a change is not allowed (a negative or non-numeric value, a minimum above a maximum, an end date before a start date, or a user who is not an admin), **when** it is saved, **then** it is refused with a clear message and the old value stays.
3. **Given** a change is saved, **when** it succeeds, **then** an audit record stores who changed it, the old value, the new value, and when.

**Notes:** Editable values stay in section 2.6 form: amounts in EGP, percentages, tiers and dates.

---

#### FR-25: Audit log

**Priority:** Must

**Story:** As a PayLink auditor, I want every money movement and every admin action written to an audit log, so that we can always show who did what, when and why.

**Acceptance criteria**

1. **Given** a money movement happens (top-up, hold, charge, release, refund, fee income or commission), **when** it is saved, **then** an audit record stores who caused it, when, why, the exact amount, and the payment reference if there is one. A movement is never saved without its audit record.
2. **Given** an admin or support employee changes something (for example a biller, a fee or limit value, an account block, or a refund approval), **when** the change is saved, **then** an audit record stores who did it, when, what changed (old value and new value) and why.
3. **Given** an audit record exists, **when** anyone tries to edit or delete it, **then** the system refuses and the record stays unchanged.

**Notes:** When the system acts by itself (for example a timeout or a callback from a biller), "who" is "system" and "why" names the event. The audit log never replaces the ledger: balances are still computed from ledger entries.

---

#### FR-26: Daily reconciliation report

**Priority:** Should

**Story:** As a support employee, I want a daily report that compares PayLink's payments with the biller's settlement file, so that I can find money that does not match.

**Acceptance criteria**

1. **Given** a biller's settlement file for a day, **when** the daily reconciliation runs, **then** the system compares every line with PayLink's payments to that biller for the same day and produces a report that shows how many payments matched and lists every difference.
2. **Given** a difference is found (the file lists a payment PayLink does not have, PayLink shows `Completed` but the file does not list it, the amounts differ, or the file lists a payment PayLink has as `Failed`), **when** the report is made, **then** each one is flagged with the payment reference, PayLink's amount, the biller's amount and the kind of difference, for support to review. No money moves automatically.
3. **Given** a payment is `Unknown`, **when** the file lists it as paid, **then** it becomes `Completed`; **when** the file does not list it, **then** it becomes `Failed` and the hold is released back to the wallet (`Refunded`).

**Notes:** Amounts in the report are exact decimals. A payment in `Unknown` is never refunded before reconciliation or a biller answer says the biller did not receive it (section 2.5).

---

#### FR-27: Refund of a completed payment

**Priority:** Could

**Story:** As a customer, I want to ask for a refund of a completed payment and have support approve it, so that I get my money back when a payment was a mistake.

**Acceptance criteria**

1. **Given** a payment is `Completed` and has no pending or approved refund, **when** its customer asks for a refund and gives a reason, **then** a refund request is saved as pending, the payment stays `Completed`, and no money moves yet. A request for any other payment is refused with a clear reason.
2. **Given** a pending refund request, **when** support approves it, **then** one refund ledger entry credits the wallet with the exact total paid (the amount plus the fee, see A-25), so the balance (the sum of ledger entries) goes up by that amount, and the request is marked approved.
3. **Given** a pending refund request, **when** support declines it with a reason, **then** no money moves and the request is marked declined.

**Notes:** Approving or declining is an audit record (FR-25). A payment can be refunded only once.

---

#### FR-28: Daily totals for admin

**Priority:** Could

**Story:** As an admin, I want to see the daily totals of payments, fees earned, commissions paid and failures per biller, so that I can follow how the business is doing each day.

**Acceptance criteria**

1. **Given** a day, **when** an admin opens the daily totals, **then** the system shows for that day the number and total amount of completed payments, the total fees earned, the total commissions paid, and the number of failed payments for each biller.
2. **Given** the totals are shown, **when** they are calculated, **then** the amounts come from ledger entries and payment records, so they match the ledger, and a day with no activity shows zeros instead of an error.
3. **Given** a user who is not an admin, **when** they ask for the daily totals, **then** the system refuses.

**Notes:** All amounts are exact decimals in EGP.

## Part C: Non-functional requirements

Owner: Ahmed (quality and DevOps lead)

Each requirement has a number, a way to measure it, and the test or report that will show the number in Phase 2. Targets marked "brief" come from the quality table in section 3.4 of the project brief. Targets marked "team" were chosen by us.

| ID | Quality | Requirement | How it is measured | Source | Priority | Related FR / hard case |
|----|---------|-------------|--------------------|--------|----------|------------------------|
| NFR-1 | Correctness | Zero double charges and zero negative wallet balances in the duplicate-request and concurrency tests. | Automated test sends the same payment 100 times at once and expects exactly 1 charge. A second test sends 50 payments at once from a wallet that covers only one and expects 1 success, 49 Rejected, balance 0 or more. | brief | Must | FR-5, FR-10, FR-12; hard cases 1 and 4 |
| NFR-2 | Performance | The system sustains 100 payments per second for 60 seconds against the mock billers, with fewer than 1% technical errors. | Load-test report (for example k6 or JMeter) showing payments per second, error rate and total payments for the 60-second run. | brief (rate), team (1% errors) | Must | FR-9 |
| NFR-3 | Resilience | When one biller is down or slow, payments to the other billers still complete. | Automated test makes the AquaCo mock time out, then runs 20 ElectroCo payments and expects all 20 Completed. | brief | Must | FR-13, FR-15; hard case 2 |
| NFR-4 | Modifiability | Adding a new biller changes only the Biller Integration module and configuration: 0 changed files in the other modules. The ElectroCo v2 change follows the same rule. | Pull-request file list for the new-biller change, checked with a script that fails if any file outside the integration module and configuration changed. | brief | Must | FR-15; hard case 8 |
| NFR-5 | Auditability | 100% of money movements and admin actions have an audit record with who, when and why. | SQL query that counts ledger entries and admin changes without a matching audit_log row. A match means audit_log.entity_type is the table name and audit_log.entity_id is the row id. The expected result is 0. Run in the integration tests. | brief | Must | FR-5, FR-25 |
| NFR-6 | Testability | At least 70% line coverage on domain logic. | JaCoCo report generated by the CI pipeline on every push. | brief | Must | All |
| NFR-7 | Configurability | A change to a fee or limit value takes effect within 60 seconds without redeploying the application. | Integration test changes a fee value through the admin API, then requests a quote within 60 seconds and expects the new fee. | team | Should | FR-24 |
| NFR-8 | Data accuracy | All money amounts use exact decimal types. 0 float or double fields hold money in the code or database. | Code search in CI for float and double money fields, plus a database schema check that all money columns are numeric(19,2). | brief (section 2.6, rounding rule) | Must | FR-16 |

### Notes

- Phase 1 only states the requirements and how each will be measured. The numbers are measured in Phase 2.
- NFR-1 to NFR-6 are the six minimum items. NFR-7 and NFR-8 are extra.

## Part D: Ambiguities, questions and decisions

### 1. Purpose

This document records details that the student brief does not fully define and that could lead teammates to implement different behaviour. It records the current working choices, their approval status, and questions that still need instructor confirmation. It separates:

- **Confirmed requirement:** explicitly stated in the brief; not changed without instructor clarification (section 2).
- **Ambiguity and working choice:** something the brief leaves open, with the current project choice and its review status (section 3).
- **Open question for the instructor:** decisions that are team assumptions and should be confirmed (section 5).

Items A-01 to A-23 were found while analysing the brief for the requirements pack. Questions found while writing stories FR-10 to FR-28 are added at the end of the table in section 3, using the next number (A-24, A-25, ...). The current submitter has approved D-01 to D-11 as working choices; each still needs the independent pull-request review described in section 4 before it is called team-confirmed.

### 2. Confirmed facts — not open questions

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

### 3. Ambiguities and decisions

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

### 4. Decision log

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

### 5. Questions to send to the instructor (priority order)

1. **Top-ups (A-08):** Is a positive amount with no maximum acceptable, and should top-ups be excluded from the daily payment limit?
2. **Daily limit (A-22, A-34):** Is it acceptable to count bill principal without the fee, use the Africa/Cairo calendar day, and reserve the allowance while a payment is held or Unknown?
3. **Inquiry validity (A-14):** Is the configurable 10-minute validity period acceptable?
4. **Authentication (A-03):** Is token-based login with CUSTOMER, AGENT, SUPPORT and ADMIN roles acceptable for this project?
5. **Rounding and promotion dates (A-17, A-18, A-35):** Is half-up rounding to two decimal places acceptable, with the mobile minimum applied after rounding and both promotion dates inclusive in Africa/Cairo time?
6. **Timeout and retries (A-36):** Should TopUpNet use the general 10-second live timeout even though it sends its final callback minutes later, with status queries 1, 5 and 15 minutes after Unknown?
7. **Idempotency and callbacks (A-37, A-38):** Are customer-scoped keys retained with payment records and HMAC-SHA-256 mock callbacks acceptable? What file marker should identify a complete settlement file?
8. **Agent wallet and refund (A-39):** Is it acceptable for an authorized agent payment to debit the customer's wallet, and for a completed-payment refund to be a separate support-approved request that returns the total without reversing commission?
9. **Notifications (A-30):** Should the three retries apply to push as well as SMS/email, and what retry delay should be used?
