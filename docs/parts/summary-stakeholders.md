# PayLink — Problem Summary & Stakeholders

## 1. Problem summary

PayLink is a bill-payment and digital-wallet backend for customers in Egypt. It allows customers to pay utility and service bills—electricity, water, mobile top-up, and internet—from money held in their PayLink wallets. Customers may use the mobile application or receive assistance from an agent operating a PayLink terminal.

The system connects customers and agents to external billers. Each biller may use a different integration method: ElectroCo uses REST/JSON, AquaCo uses SOAP-style XML over HTTP, TopUpNet uses an asynchronous REST/JSON flow, and NetCo uses a daily CSV batch process (NetCo is optional for the required first implementation).

A typical payment starts when a customer selects a biller and provides the required account identifier, such as a meter number or phone number. PayLink performs a bill inquiry when supported, calculates the applicable service fee, and displays the bill amount, fee, and total before payment. Before contacting the biller, the system checks applicable account and payment rules and reserves the required wallet funds. It then sends the payment to the biller and handles the response. A confirmed payment is completed; a refused payment fails and its held funds are released; a timeout becomes **Unknown** until later confirmation or reconciliation establishes the outcome.

PayLink must protect customers and the business from incorrect money movements. It therefore records wallet movements in a ledger, avoids duplicate charges when a request is repeated, applies payment limits and fee rules, records auditable actions, and supports notifications and operational follow-up. The system must also be extensible: adding or changing a biller should be isolated to its integration rather than requiring unrelated modules to change.

**In short:** PayLink provides a reliable way to pay bills from a wallet while keeping payment state, wallet funds, biller communication, fees, and records consistent—even when an external biller or notification provider fails.

## 2. Problem, goals, and scope

### 2.1 Problem being solved

- Customers need a convenient way to pay bills without visiting each service provider.
- Billers need payments to be delivered and recorded correctly.
- PayLink must avoid double charging, negative wallet balances, and returning money before it is known that a biller did not receive a payment.
- Operations/support staff need traceable payment history and records to investigate problems.

### 2.2 Main system goals

1. Allow customers to register, hold wallet funds, top up, inquire about bills, and pay bills.
2. Apply the correct verification limits, payment limits, service fees, and applicable promotions.
3. Record every money movement through ledger entries rather than directly overwriting a balance.
4. Handle successful, failed, delayed, and uncertain biller responses safely.
5. Support different biller protocols behind a consistent integration boundary.
6. Provide useful notifications, audit records, and operational visibility.

### 2.3 Scope boundaries

**In scope for the project:** wallet and account operations, biller catalog, bill inquiry, bill payment, fees, biller integrations, payment states, notifications, auditability, and the other modules and quality requirements in the student brief.

**Explicitly optional or later/evolution scope:** NetCo batch integration is optional; Fraud Checks and Reconciliation are marked as extra modules in the module list, although related functional requirements are still listed in the brief. The final phase also includes the ElectroCo API v2 change and architecture evolution described in the brief.

This summary does not assume a production banking/card processor, real SMS provider, or real biller credentials. The brief describes mock billers and simulated card top-up for the project.

## 3. Stakeholders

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

### 3.1 Important external systems

- **ElectroCo:** electricity biller; REST/JSON; inquiry by meter number; payment is confirmed immediately under the stated mock contract.
- **AquaCo:** water biller; SOAP-style XML over HTTP; slower response and different field names/error codes.
- **TopUpNet:** mobile top-up biller; REST/JSON; initially responds `accepted`, then sends a later callback with `success` or `failed`.
- **NetCo:** internet biller; daily CSV batch process; optional.
- **Notification services:** SMS, email, and push delivery services. The brief requires handling notification failures and retries.

### 3.2 Stakeholder/permission caution

The brief identifies the roles and some of their actions, but it does not fully define the authentication mechanism, detailed role-permission matrix, or approval workflow. Those details are recorded as open questions in `ambiguities.md` rather than silently assumed here.

## 4. Confirmed business facts relevant to requirements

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


