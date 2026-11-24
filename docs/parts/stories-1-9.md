# PayLink — User Stories FR-1 to FR-9

## Writing conventions

- The FR identifier and priority are copied from the student brief. `Must`, `Should` and `Could` are requirement priorities, not estimates of effort.
- Each story uses the team format: ID and priority, the "As a / I want / so that" sentence, and acceptance criteria written as Given / When / Then.
- Amounts are in EGP with two decimals. Phone numbers and card details in the examples are fake test data.
- Business numbers (limits, fees) come from configuration, not from code.
- Details the brief does not define are decided in `ambiguities.md` (the A-numbers below point to it).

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

## FR-1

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

## FR-2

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

## FR-3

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

## FR-4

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

## FR-5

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

## FR-6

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

## FR-7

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

## FR-8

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

## FR-9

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
