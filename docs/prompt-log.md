# Prompt Log

| Date | Author | Stage | Tool and model | Prompt / request | Summary of answer | Verdict (accepted, fixed, rejected) and why |
|------|--------|-------|----------------|------------------|-------------------|---------------------------------------------|
| 2026-11-21 | Ahmed Mansour | DevOps foundation | Claude (Sonnet 5.5) | See Prompt 1 below: structured request for a Spring Boot repo foundation with Docker, compose and CI files. | A zip with a Spring Boot app, Dockerfile, docker-compose.yml, CI workflow, README and upload steps. | Fixed: the AI warned that the .github folder might not upload, but did not say that .gitignore, .dockerignore and .env.example would also be skipped because they are hidden files. I found them missing in the repo and created them manually with Add file > Create new file. |
| 2026-11-21 | Ahmed Mansour | DevOps foundation | Claude (Sonnet 5.5) | See Prompt 2 below: improved prompt that lists the hidden dot-files. | A file list marked upload or create manually, full file contents. | Accepted: the answer now marks every dot-file as create manually. |
| 2026-11-24 | Ahmed Mansour | Design and requirements | Claude (Sonnet 5.5) | See Prompt 3 below: first structured request for the class diagram, ER diagram, payment state diagram and non-functional requirements. | Four files: class.puml, er.puml, state-payment.puml and nfr.md. The state diagram matched the 9 transitions in section 2.5 of the brief. | Fixed: the first class diagram drew all 8 module packages side by side and was far too wide to read on a PDF page. It was found by rendering the file with PlantUML, and the AI rebuilt it as a taller, more compact diagram. |
| 2026-11-24 | Ahmed Mansour | Design | Claude (Sonnet 5.5) | See Prompt 4 below: improved prompt that requires a readable page, defined types and the same attributes as the ER diagram. | A list of differences between the class diagram and the ER diagram, and corrected files. | Fixed: the compact class diagram had dropped more than 30 attributes that exist as ER columns, used different names in two places (actor/entity against actor_type/entity_type, key/value against setting_key/setting_value), and used two classes that were never defined (Quote and FraudResult). The classes now match the ER columns and both classes are defined. |
| 2026-11-24 | Ahmed Mansour | Design | Claude (Sonnet 5.5) | See Prompt 5 below: review of the ER diagram for data integrity and requirement coverage. | A list of integrity problems with the exact fix for each. | Fixed: five one-to-one links had no unique constraint (wallet, hold, commission, fee_rule, idempotency_record), the idempotency key was not unique per account, the Account to Wallet relationship pointed the wrong way (system wallets have no account), and FR-4 top-up source (card or agent cash) was not stored. I checked each one against the brief and added the unique markers, the corrected relationship and the top_up_source column. |
| 2026-11-24 | Ahmed Mansour | Requirements | Claude (Sonnet 5.5) | See Prompt 6 below: review of the non-functional requirements for vague wording and measurability. | A list of vague items with fixes and a corrected nfr.md. | Fixed: NFR-5 said "matching audit_log row" without saying what a match is, so I defined it as entity_type equal to the table name and entity_id equal to the row id. Accepted: the other 7 requirements each have a number, a way to measure it and an expected result, and the table renders with the same number of columns in every row. |
| 2026-12-14 | Ahmed Mansour | Implementation (Phase 2) | Claude (Sonnet 5.5) | See Prompt 7 below: Accounts and Wallet module with ledger, holds, locking and migrations for the ER diagram. | A wallet service with storage ports, in-memory and PostgreSQL stores, controllers and migrations V2 to V7. | Fixed: the first design read the available and the held balance with two separate queries, which can show a total that never existed while a hold is being saved. It was replaced by one query that reads both. I checked it with unit tests and with a real PostgreSQL (2 and 20 threads at the same moment). |
| 2026-12-14 | Ahmed Mansour | Testing (Phase 2) | Claude (Sonnet 5.5) | See Prompt 8 below: unit tests for the four fraud rules with boundary values. | A test class with 15 tests for blocked account, single limits, daily limit, Cairo day and velocity. | Fixed: the AI's test expected a BASIC account to pay 10,000 EGP, but the daily limit of 5,000 EGP rejects it first. The test failed when I ran it, and I changed it to use a verified account. |
| 2026-12-15 | Ahmed Mansour | Design check (Phase 2) | Claude (Sonnet 5.5) | See Prompt 9 below: compare the ER diagram with the migrations. | A table of differences: the migrations use timestamptz, the ER diagram says timestamp, in 26 columns. | Fixed: the AI had changed the type in the migrations without updating the diagram. I updated the diagram, and a script now finds 0 differences in 187 columns. |
| 2026-12-14 | Ahmed Mansour | DevOps (Phase 2) | Claude (Sonnet 5.5) | See Prompt 10 below: add a RabbitMQ broker to docker compose. | A compose file with a broker service, its health check and connection settings for the app. | Rejected in part: the first version made the app wait for the broker to be healthy. Nothing uses the broker yet, and a slow start would make the CI docker job fail, so I removed that dependency until the publisher exists. |
| 2026-12-14 | Ahmed Mansour | Testing (TDD) | Claude (Sonnet 5.5) | See Prompt 11 below: four commits for the rule that a wallet balance never goes negative. | Scaffold, failing tests, implementation, clean-up, with the test count after each commit. | Accepted: I replayed the four commits on a clean copy and saw 56 tests pass, then 20 fail, then 76 pass, then 76 pass. |
| 2026-11-23 | Mahmoud Sultan | Requirements | ChatGPT (GPT-6) | See Prompt 1 below: initial and improved prompts for (a) the problem summary and stakeholders and (b) the user stories FR-1 to FR-9. | (a) A problem summary, scope, stakeholder table and confirmed business facts. (b) Nine user stories with Given/When/Then criteria. | Fixed: both initial prompts were too broad. (a) gave no traceability to the brief, so the improved prompt asked for source-only facts and regulators are now listed as indirect stakeholders. (b) did not protect the priorities or stop invented rules, so the improved prompt kept the exact FR IDs and priorities; I checked that FR-2 is Should and the rest are Must. |
| 2026-11-24 | Mahmoud Sultan | Requirements | ChatGPT (GPT-6) | See Prompt 2 below: asked Claude to explain the brief, to write my four files, and to review them before upload. | An explanation of the brief, a first draft of my files, and a review that found a table broken by blank lines, decisions still pending, and stories too general to test. | Fixed: the first draft added rules the brief does not state (a 10,000 EGP top-up maximum, a fixed 10-minute inquiry validity). I removed the maximum and kept the 10 minutes as a labelled assumption. I checked the numbers against the brief myself. |
| 2026-11-24 |  Mark Emad | Requirements (FR-19 to FR-24) | Claude (Sonnet 5.5) | See Prompt 1 below: initial request for FR-19 to FR-24 user stories. | The AI refused to generate the user stories because it could not locate the file containing FR-19 to FR-24 in its workspace context. | **Rejected:** The AI did not read the attached brief properly because the file path constraint pointed to a repo path instead of the uploaded PDF. | 
| 2026-11-24 | Mark Emad | Requirements (FR-19 to FR-24) | Claude (Sonnet 5.5)  | See Prompt 2 below: follow-up after the AI could not access the requirements. | The AI still refused to write the stories, stating it could not reach the requirements document and would not invent requirements. | **Rejected:** Needed an explicit constraint instructing the AI not to look for repo paths and instead use only the uploaded brief PDF. | 
| 2026-11-24 | Mark Emad | Requirements (FR-19 to FR-24) | Claude (Sonnet 5.5)  | See Prompt 3 below: revised source restrictions for FR-19 to FR-24. | Generated `user stories 19-24.md` with Given/When/Then acceptance criteria for FR-19 through FR-24, but included Module and Design Pattern labels inside each story. | **Fixed:** The draft covered the rules accurately, but included Module and Design Pattern tags that did not belong in the user story format. | 
| 2026-11-24 | Mark Emad | Requirements Review (FR-19 to FR-24) | Claude (Sonnet 5.5)  | See Prompt 4 below: strict review of the user stories. | Removed all Module and Design Pattern references from `user stories 19-24.md` and listed the specific edge-case fixes (velocity window clarity, audit log immutability, and retry counts). | **Accepted:** Clean, beginner-friendly stories matching team conventions and Section 2.6 rules without leaking design patterns. | 
| 2026-11-24 | Mark Emad | Requirements (FR-25 to FR-28) | Claude (Sonnet 5.5)  | See Prompt 5 below: request for FR-25 to FR-28 user stories. | Generated `user stories 25-28.md` covering immutable audit logs (FR-25), daily settlement reconciliation (FR-26), customer-requested/support-approved refunds (FR-27), and admin daily totals (FR-28) with exact decimals. | **Accepted:** Accurately captured ledger-derived totals, Unknown-state reconciliation rules, and audit logging without design pattern labels. | 
| 2026-11-24 | Mark Emad | Use Cases (UC-01 to UC-28) | Claude (Sonnet 5.5) | See Prompt 6 below: initial request for use cases UC-01 to UC-28. | Generated an initial use-case draft, but referenced wrong/unintended background files instead of strictly aligning with the three team story files (`1-9`, `10-18`, `19-28`) and the brief. | **Rejected:** Used wrong source context; re-prompted to explicitly restrict inputs to `stories-1-9.md`, `stories-10-18.md`, `stories 19-28.md`, and the brief. | 
| 2026-11-24 | Mark Emad | Use Cases (UC-01 to UC-28) | Claude (Sonnet 5.5) | See Prompt 7 below: revised use-case request with source constraints. | Generated `use cases 1-28.md` mapping all 28 functional requirements into structured use cases grouped by module. | **Fixed:** All 28 use cases were present, but needed a strict review for step ordering, module naming consistency, and hard-case coverage. | 
| 2026-11-24 | Mark Emad | Use Cases Review (UC-01 to UC-28) | Claude (Sonnet 5.5)  | See Prompt 8 below: strict review and correction of the use cases. | Identified and fixed 4 issues: aligned UC-09/UC-12 step ordering with Section 2.2 & 2.5, clarified ledger hold/release mechanics, standardized all 8 module names to Section 3.1, and added missing hard cases (NetCo batch, notification retries, post-completion refund vs. Failed refund). | **Accepted:** Verified every state transition (`Initiated` -> `FundsHeld` -> `SentToBiller` -> `Completed`/`Failed`/`Unknown` -> `Refunded`) and exact decimal rule against the brief. | 
| 2026-11-24 | Mark Emad | Design (Use Case Diagram) | Gemini (3.8 Flash) | See Prompt 9 below: initial use-case diagram request. | Generated a `left to right direction` PlantUML diagram with all 28 use cases, actors, and `<<include>>`/`<<extend>>` arrows. | **Rejected:** When rendered, the diagram was far too wide to fit on a PDF page, with tangled diagonal arrows and scattered actors. | 
| 2026-11-24 | Mark Emad | Design (Use Case Diagram) | Gemini (3.8 Flash) | See Prompt 10 below: revised portrait-layout diagram request. | Generated a portrait-oriented (`top to bottom direction`) PlantUML diagram modeled on the RMO reference layout: external system actors at the top, a 2×4 grid of the 8 modules in the center, color-coded human actors at the bottom, orthogonal (`linetype ortho`) arrows, and a legend. | **Accepted:** Renders cleanly onto a single portrait PDF page with readable grouping, clear actor color-coding, and zero design-pattern clutter. | 
| 2026-11-22 | Ahmed Hassan | Requirements | Instinct (Private Beta) | See Prompt 1 below: request summary for FR-10 to FR-18 user stories. | Nine stories covering deduplication, allowed states, holds, timeouts, callbacks, adapters, fees, commission and limits. Unspecified fee/limit, rounding and retry details are labelled proposed decisions rather than official rules. | Fixed: self-review checked the draft against sections 2.5 and 3.2, preserving Unknown funds and the original Must/Should priorities; unspecified details remain labelled proposed decisions. |
| 2026-11-22 | Ahmed Hassan | Design | Instinct (Private Beta) | See Prompt 2 below: request summary for the pay-bill and failed-payment-refund sequence diagrams. | PlantUML sources show inquiry/quote, atomic hold, success/refusal/Unknown, delayed callback deduplication and a once-only ledger release before Refunded. Study notes explain the money example and questions for the TA. | Fixed: self-review kept Completed terminal, separated optional FR-27, and clarified that notification failure cannot undo a committed financial outcome. |
| 2026-11-22 | Ahmed Hassan | Review preparation | Instinct (Private Beta) | See Prompt 3 below: actual follow-up request to complete the remaining items. | Prepared the documentation branch for teammate review, checked the log against the real drafting history, and kept unresolved decisions and personal review status visible. | Accepted: the follow-up was used to prepare the documentation branch and reconcile the log with the drafting history. This does not claim that Ahmed studied or approved the technical choices. |
| 2026-12-15 | Mahmoud Sultan | Pattern note: Observer | Claude (Sonnet 5.5) | Prompt 1 below: refactoring `PaymentService.complete` to apply the Observer pattern with explicit constraints and trade-offs. | A refactored Observer structure (`PaymentEvent`, `PaymentObserver`, `PaymentEventPublisher`, `NotificationObserver`) and a short trade-offs summary. | Fixed: kept the core decoupling structure, but addressed key gaps in the final code—separating per-channel delivery so an SMS failure does not block push, switching to `CopyOnWriteArrayList` instead of `ArrayList`, adding duplicate-event protection (`DuplicateEventTest`) and retry tracking (`RetryPolicy`), and flagging post-commit event publishing for the team. |
| 2026-12-16 | Mahmoud Sultan | Notifications: email channel | Claude (Sonnet 5.5) | Prompt 2 below: extending the Observer notification flow to support email templates alongside SMS and push using a strict TDD cycle. | An email channel implementation structured across three TDD commits: failing tests first, email templates and channel wiring, and a final cleanup. | Fixed: the initial green implementation broke an existing test (`NotificationTemplateTest`) that explicitly asserted no email template existed. Updated the outdated assertion to match the new specification and made email dispatch conditional on a configured email provider so existing SMS/push setups remain unaffected. |
| 2026-12-15 | Ahmed Hassan | Implementation (Phase 2) | Instinct (Private Beta) | See Prompt 4 below: build the Payments part of Phase 2 against migrations V3 and V4, the ADRs and issue #26, in the style of the accounts module. | Three packages (`payment`, `fees`, `billercatalog`), 85 unit tests on in-memory storage, the two pattern notes and a page for the endpoints. | Fixed: the tests found three real defects in the first version. A rejected payment lost its reason, the biller reference was only saved when a payment completed so a late callback could not find an Unknown payment, and the re-check before paying sent the old bill amount to the biller, which hid a changed bill. All three were fixed and the suite of 162 tests is green. |
| 2026-12-15 | Ahmed Hassan | Documentation (Phase 2) | Instinct (Private Beta) | See Prompt 5 below: cover the whole checklist of issue #26 and the documentation items that belong to me. | The State and Strategy pattern notes, the pattern table, the OpenAPI annotations and a module page, and two rows of this log. | Rejected: the first plan added a new migration that seeded the three billers so the demo would have data. The migrations belong to the schema owner (ADR 0003), so it was dropped and the catalog is filled through the admin endpoints instead. |
| 2026-12-16 | Mahmoud Sultan | CI fix | Claude (Sonnet 5.5) | See Prompt 8 below: I pasted the failing "Build the application image" log, and later said that re-running did not help. | First answer: wait and re-run, because the 429 from Docker Hub is probably temporary. Second answer: pull the base images from the public AWS mirror (public.ecr.aws) instead of Docker Hub. | Fixed: re-running several times did not help, so the first answer was wrong. The mirror worked for the Dockerfile (build-and-test turned green). While applying it I broke docker-compose.yml with a formatting mistake (YAML error) and fixed it in a second commit. |
| 2026-12-17 | Mahmoud Sultan | CI fix | Claude (Sonnet 5.5) | See Prompt 9 below: the docker check failed after Ahmed merged main into our branches; I pasted the Docker files and then the docker compose logs. | Claude found in the logs that two beans were both named paymentEventPublisher (Payments and Notifications), so the app did not start and the health check failed. | Fixed: the bean name in my NotificationConfig was written by Claude and clashed with the Payments bean. I renamed mine to notificationEventPublisher on both branches (PR #34 and PR #39); CI runs #229 to #232 are green. |
| 2026-12-17 | Mark Emad | Patterns (Phase 2) | DeepSeek | See Prompt 11 below: write Adapter, Factory and Command pattern notes matching the repository style. | Draft notes for rows 4 and 6 of `docs/patterns/README.md`, but kept the old `billerintegration` package path and omitted risks in the critique. | Fixed: corrected the paths to `com.paylink.biller` and `com.paylink.payment.api`, added the real risks (process-local `billIds` cache, callback secret verification, retry command recording) and verified against `BillerAdapterFactoryTest`, `HardCase8NewBillerTest` and `StatusQueryRetryTest`. |
| 2026-12-17 | Mark Emad | Integration (Phase 2) | DeepSeek | See Prompt 12 below: diagnose RabbitMQ `PRECONDITION_FAILED` on `paylink.events.dlx` and missing `reconciliation.settlement-file` queue. | First plan kept both `BrokerConfiguration` and `ReconciliationConfiguration` topologies and two `MessageConverter` beans, and kept `SettlementFileRabbitForwarder`. | Rejected in part: two parallel queues and duplicate publishers would leave `paylink.reconciliation` unconsumed and risk non-JSON fallback. Unified on `BrokerTopology` (`paylink.reconciliation`), removed `SettlementFileRabbitForwarder`, made `RabbitEventForwarder` run `AFTER_COMMIT`, and updated `ReconciliationBrokerTest`. |
| 2026-12-18 | Mark Emad | Notifications integration (Phase 2) | DeepSeek | See Prompt 13 below: connect Notifications to the broker so live payments send SMS/push and persist notifications. | Initial wiring left `NotificationConfig` on `InMemoryNotificationRepository` and had no consumer for `paylink.notifications`. | Fixed: added `NotificationRabbitListener` on `BrokerTopology.NOTIFICATIONS_QUEUE`, `JdbcNotificationRepository`, `Notification.restore(...)`, and migration `V10__notifications_persistence.sql` (UUID `id`, `message` column) to match the domain model. |
| 2026-12-18 | Mark Emad | CI, Docker and coverage (Phase 2) | DeepSeek | See Prompt 14 below: fix Docker/YAML/Maven failures and raise biller + reconciliation branch coverage to ≥70%. | First fix left duplicated `rabbitmq.listener.simple` lines in `application.yml` (SnakeYAML line 36 error), duplicated `spring-boot-starter-amqp` in `pom.xml`, and called non-existent `ReconciliationReport.recordCount()`. | Fixed: removed the duplicated YAML and POM blocks, replaced the invalid assertion with `differences().size()`, added `ElectroCoMockControllerTest.statusRejectsInvalidJson`, and raised `biller`/`reconciliation` coverage with unit tests for parser, controller, adapters, mock faults and config classes. |
## Full prompts

### Ahmed Mansour

### Prompt 1

Role: You are a DevOps engineer helping a student set up a project github repository.

Context: I am the DevOps lead of a 4-person team building "PayLink", a Spring Boot java bill-payment backend with a PostgreSQL database. I need the repository foundation for Phase 1: a Dockerfile, a docker-compose.yml that starts the app and the database, a GitHub Actions CI workflow, builds and tests on every push, a README, and the docs folders. I will put the files in my GitHub repository using the GitHub website not with commands.

Constraints:
- I do not use git commands. Every step must be done in the GitHub website.
- The app only needs one health endpoint and one test for now.
- Use PostgreSQL and keep database passwords out of the code.

Output: the files as a ready-to-upload project

### Prompt 2

Role: You are a DevOps mentor helping a student who only uses the GitHub website and never uses git commands.

Context: I am the DevOps lead of a 4-person university team building "PayLink", a Spring Boot java bill-payment backend. I need a repository foundation: Dockerfile, docker-compose.yml, a GitHub Actions CI workflow, .gitignore, .dockerignore, .env.example, README, and docs folders. I will upload your files through the GitHub website (Add file > Upload files).

Constraints:
- Browser drag-and-drop upload may skip hidden files and folders that start with a dot (.gitignore, .dockerignore, .env.example, .github/). List every dot-file in your output.
- No git commands anywhere. Every step must be done in the GitHub website.
- Do not assume my repo protection settings. My repo is private on a free plan, wait until the TA mail me back.

Output: 
1. a file list marked "upload" or "create manually"
2. the full contents of every file

### Prompt 3

Role: You are a software architect helping a university team design a bill-payment backend.

Context: Our team of 4 is building "PayLink", a Spring Boot backend where customers pay utility bills from a digital wallet. I attach the project brief. I own the domain model files for Phase 1.

Constraints:
- Use PlantUML for all diagrams.
- Follow sections 2.3, 2.5, 2.6, 3.1 and 3.4 of the brief for the terms, payment states, business rules, modules and design patterns.
- Money must use exact decimal types, and balances must be computed from ledger entries.
- Keep it beginner-friendly: short names and no unnecessary classes.

Output:
1. docs/design/class.puml
2. docs/design/er.puml with at least 10 tables
3. docs/design/state-payment.puml with exactly the states and transitions in section 2.5
4. docs/parts/nfr.md with at least 6 measurable non-functional requirements

### Prompt 4

Role: You are a software architect and a strict reviewer of UML diagrams.

Context: I am building the domain model for "PayLink", a Spring Boot bill-payment backend. My first class diagram was unreadable: all the packages were drawn side by side and the image was far too wide for a PDF page. I attach class.puml and er.puml.

Constraints:
- The class diagram must fit on one portrait page when rendered (taller than wide).
- Every type used in an attribute or method must be defined in the diagram.
- Each persistent class must have the same attributes as its ER table (class names in CamelCase, table columns in snake_case). List every difference.
- Do not delete attributes to make the diagram smaller. Remove unneeded classes instead.
- Render the diagrams with PlantUML to check the syntax, and tell me what you could not verify.

Output:
1. a table of every difference between the class diagram and the ER diagram
2. the corrected .puml files

### Prompt 5

Role: You are a database designer reviewing an ER diagram for a payment system that must never charge a customer twice.

Context: "PayLink" is a Spring Boot bill-payment backend with wallets, a ledger and idempotent payments. I attach er.puml and class.puml. Relevant requirements are FR-4 (top-up by simulated card or agent cash), FR-5 (balances come from ledger entries), FR-10 (same idempotency key returns the original result) and FR-12 (funds held before calling the biller).

Constraints:
- Check that every one-to-one or one-to-zero-or-one relationship is enforced by a unique constraint.
- Check that the same account cannot reuse an idempotency key.
- Check that the optional or mandatory side of each relationship matches the nullable columns (for example wallets that belong to the system and have no account).
- Check that each requirement above can be stored in the tables.
- Only list real problems. Say "no problem found" for each check that passes.

Output: a list of problems, each with the table or relationship, why it matters and the exact fix.

### Prompt 6

Role: You are a quality engineer reviewing non-functional requirements for a student project.

Context: I attach nfr.md with 8 non-functional requirements for "PayLink", er.puml, and the quality table from section 3.4 of the project brief.

Constraints:
- Each requirement must have a number, a measurement method that another person could run, and an expected result.
- Every table or column named in a measurement must exist in er.puml.
- Mark every vague word (for example "matching", "fast", "enough") and replace it with a definition.
- Check that every row of the table has the same number of columns so it renders on GitHub.

Output: a list of vague or unmeasurable items with the fix for each, then the corrected nfr.md.

### Prompt 7

Role: You are a senior Java and PostgreSQL developer.

Context: PayLink is a Spring Boot (Java 21) bill-payment backend. I own the Accounts and Wallet module. I attach the ER diagram, the class diagram and the requirements decisions A-01 to A-39. A balance must be computed from ledger entries and never stored. A wallet must never go negative, even when two payments arrive at the same moment.

Constraints:
- Plain Java services without Spring code, with ports for storage, so they can be unit tested. PostgreSQL storage with JdbcTemplate.
- Lock the wallet row (SELECT ... FOR UPDATE) for every change. Reserve, capture and release must be safe to call twice.
- Every ledger entry gets an audit record in the same transaction.
- Flyway migrations for all tables of the ER diagram, in the order of the foreign keys.
- Beginner-friendly code. Say what you could not test.

Output: the code, the migrations and a list of risks.

### Prompt 8

Role: You are a test engineer.

Context: The fraud check is a chain of four rules: blocked account, single-payment limits (5 and 10,000 EGP), daily limit (5,000 EGP for BASIC and 30,000 EGP for VERIFIED accounts, a day is a calendar day in Cairo) and velocity (more than 5 payments in 60 seconds blocks the account for 10 minutes). The limits come from a ConfigProvider.

Constraints:
- JUnit 5 only, in-memory fakes and a clock that tests can set.
- For each limit test the value exactly at the limit and one piaster above.
- Test the midnight boundary in Cairo. Payments in the states REJECTED, FAILED and REFUNDED must not count for the daily limit.

Output: the test class and a list of boundaries that are still not covered.

### Prompt 9

Role: You are a database reviewer.

Context: I attach er.puml and the migrations V2 to V7 of a PostgreSQL schema.

Constraints:
- Compare table names, column names, column types, unique constraints and nullable columns.
- List every difference. Do not change the ER diagram silently.

Output: a table with the difference and the fix, for the diagram or for the migration.

### Prompt 10

Role: You are a DevOps engineer.

Context: docker-compose.yml starts the Spring Boot app and PostgreSQL. I need RabbitMQ for the event-driven parts (Notifications and Reconciliation). The CI job runs docker compose up and waits up to 2 minutes for /actuator/health.

Constraints:
- A health check for the broker.
- The app must not fail to start because of the broker unless the app already uses it.
- No real passwords. Explain the effect on the CI time.

Output: the compose file and a list of risks.

### Prompt 11

Role: You are a TDD coach.

Context: WalletService.reserve must refuse a hold when the available balance is lower than the amount, so the balance never goes negative.

Constraints:
- Four commits. Commit 1 compiles and passes. Commit 2 contains only tests and fails for the right reason. Commit 3 has the smallest code that makes the tests pass. Commit 4 is a refactoring that does not change the behaviour.
- Run the tests after each commit and report the numbers.

Output: the files of each commit and the test counts.

### Mahmoud Sultan

### Prompt 1

(a) Problem summary and stakeholders

Initial prompt:

Summarize PayLink and list its stakeholders.

Improved prompt:

Role: Act as a requirements analyst.

Context: Use only the PayLink Student Brief. Write a concise but complete problem summary.

Constraints:
- Separate direct users from indirect stakeholders; identify each stakeholder's responsibility and interaction.
- Preserve the named billers and their protocols.
- Label anything not explicitly defined as an open question.
- Do not invent production integrations or unspecified workflows.

Output: Structured Markdown.

(b) User stories FR-1 to FR-9

Initial prompt:

Write user stories for the first nine PayLink requirements.

Improved prompt:

Role: Act as a senior business analyst.

Context: Convert only FR-1 through FR-9 in the PayLink Student Brief into user stories.

Constraints:
- Preserve each exact FR ID and priority.
- For every story provide testable Given/When/Then acceptance criteria.
- Do not add unsupported business rules.
- Add notes for dependencies and move unspecified details to a separate ambiguity register.

### Prompt 2

The messages I sent to Claude, in order (the first and the last two are translated from Arabic):

Question 1 (with the brief PDF attached):

I have this assignment in my software course and I want you to explain everything to me in detail. My team and I split the tasks and mine is Teammate 1. I want you to do it with the greatest accuracy and meet the requirements exactly, so that I get the full mark and nobody can fault my work, and it should be premium work.

Question 2 (with a screenshot of our team split attached): I asked Claude to write my four Teammate 1 files (summary, stakeholders, user stories FR-1 to FR-9, ambiguities). This is a summary, not the exact wording.

Question 3 (with my own four files attached):

Is everything fine, should I upload?

Question 4:

Then fix all of this and give me the final version.

### Prompt 3

```text
Role: You are a senior Java developer refactoring a payment service.

Context: PayLink is a Spring Boot bill-payment backend. When a payment reaches Completed or Failed,
the customer must get an SMS and a push message. The code below calls both providers directly.

Constraints:
- Apply the Observer pattern.
- A failing provider must never roll back or fail the payment.
- No message is sent while a payment is Unknown.
- The payment code must not know which observers exist.

Output: the refactored code, key edge cases to watch for, and one short paragraph on the trade-offs.
```

### Prompt 4

Context: PayLink Phase 2 (`Notifications` module).

Now that SMS and push notifications are decoupled via the Observer pattern, help me extend the module to support the email channel as well:
- Follow a clean 3-step TDD cycle (failing tests first, minimal implementation, then cleanup).
- Add email templates and wire the email channel without breaking existing SMS/push behavior when no email provider is configured.
- Highlight any existing unit tests or assumptions that might conflict with adding the new channel so I can review and update them cleanly.

### Prompt 5

I keep re-running the job and it still does not accept it. What else should I do, since you told me to re-run it?

Before this I pasted the log of the failed "Build the application image" step, which ended with "429 Too Many Requests: too many failed login attempts for username or IP address".

### Prompt 6

These are the Docker files (Dockerfile and docker-compose.yml). When my friend merges the pull request, the docker check fails. I want to solve the problem.

Then I pasted the output of the "Show logs if something failed" step from the failed docker job, with no extra words.


### Mark Emad

#### Prompt 1
You have the files 
Role: you are a system analyst helping a student write the user stories from FR-19 to FR-24

context:  Our team of 4 is building "PayLink", a Spring Boot backend where customers pay utility bills from a digital wallet. i'am assigned with fr

constrains:
-.md has the fr in it
- Follow sections 2.3, 2.5, 2.6, 3.1 and 3.4 of the brief for the terms, payment states, business rules, modules and design patterns.
- Money must use exact decimal types, and balances must be computed from ledger entries.
- Keep it beginner-friendly: simple acceptance criteria(three Ac) 


output:
docs/parts/stories-19-24.md
#### Prompt 2

You have the files 
Role: You are a system analyst helping a student write the user stories from FR-19 to FR-24

Context:  I'm making user stories from functional requirements; you didn't do anything
because you didn't see the document that includes the requirements

constrains:
-.md has the fr in it
- Follow sections 2.3, 2.5, 2.6, 3.1, and 3.4 of the brief for the terms, payment states, business rules, modules, and design patterns.
- Money must use exact decimal types, and balances must be computed from ledger entries.
- Keep it beginner-friendly: simple acceptance criteria(three Ac) 


Output:
docs/parts/stories-19-24.md

#### Prompt 3

You have the files 
Role: You are a system analyst helping a student write the user stories from FR-19 to FR-24

Context:  I'm making user stories from functional requirements; you still can't write docs/parts/stories-19-24.md, because the document with FR-19 to FR-24 isn't anywhere I can reach, and I won't invent requirements for a graded brief.

constrains:
-.md has the fr in it
-don't use the project files; write them from the file I am going to give you
- Follow sections 2.3, 2.5, 2.6, 3.1, and 3.4 of the brief for the terms, payment states, business rules, modules, and design patterns.
- Money must use exact decimal types, and balances must be computed from ledger entries.
- Keep it beginner-friendly: simple acceptance criteria(three Ac) 

Output:
.md file with a name "user stories 19-24"

#### Prompt 4
You have the files 
Role: You are a system analyst and a strict reviewer 

Context: the user stories should not include Module and Pattern
constrains:
-.md has the fr in it
-don't use the project files; write them from the file I am going to give you
- Follow sections 2.3, 2.5, 2.6, 3.1, and 3.4 of the brief for the terms, payment states, business rules, modules, and design patterns.
- Money must use exact decimal types, and balances must be computed from ledger entries.
- Keep it beginner-friendly: simple acceptance criteria(three Ac) 


Output:
Reviewed .md file with a name "user stories 19-24"
any problems in the fr should be mentioned here to me and fixed in the file

#### Prompt 5

You have the files 
Role: You are a system analyst helping a student write the user stories from FR-19 to FR-24

Context:  you are working on user stories from 25-28
constrains:
-.md has the fr in it
-don't use the project files; write them from the file I am going to give you
- Follow sections 2.3, 2.5, 2.6, 3.1, and 3.4 of the brief for the terms, payment states, business rules, modules, and design patterns.
- Money must use exact decimal types, and balances must be computed from ledger entries.
- Keep it beginner-friendly: simple acceptance criteria(three Ac) 
-don't put the model or design pattern in the file

Output:
.md file with a name "user stories 25-28"

#### Prompt 6

You have the files 
Role: You are a system analyst helping a student make use cases from 1-28 from user stories and the requirements

Context:  You are working on use cases
constrains:

-don't use the project files; write them from the file I am going to give you
- Follow sections 2.3, 2.5, 2.6, 3.1, and 3.4 of the brief for the terms, payment states, business rules, modules, and design patterns.
- Money must use exact decimal types, and balances must be computed from ledger entries.
- Keep it beginner-friendly 
-Don't put the model or design pattern in the file

Output:
.md file with a name "use cases 1-28"

#### Prompt 7
You have the files 
Role: You are a system analyst helping a student make use cases from 1-28 from user stories and the requirements

Context:  You are working on use cases
constrains:

-don't use the project files; write them from the file I am going to give you
- Follow sections 2.3, 2.5, 2.6, 3.1, and 3.4 of the brief for the terms, payment states, business rules, modules, and design patterns.
- Money must use exact decimal types, and balances must be computed from ledger entries.
- Keep it beginner-friendly 
-Don't put the model or design pattern in the file
-use fr 1-9 10-18 19-28 and brief

Output:
.md file with a name "use cases 1-28"

#### Prompt 8
You have the files 
Role: You are a system analyst and a strict reviewer. Review the use cases and fix anything you find wrong and write what you found 

Context:  You are working on use cases and they need extensive review
constrains:

-don't use the project files; write them from the file I am going to give you
- Follow sections 2.3, 2.5, 2.6, 3.1, and 3.4 of the brief for the terms, payment states, business rules, modules, and design patterns.
- Money must use exact decimal types, and balances must be computed from ledger entries.
- Keep it beginner-friendly 
-Don't put the model or design pattern in the file
-use fr 1-9 10-18 19-28 and brief

Output:
.md file with a name "use cases 1-28"

#### Prompt 9
You have the files 
Role: You are a system analyst you are helping a student make a use case diagram

Context:  You are working on use cases, and they need extensive review
constrains:

-Don't use the project files; write them from the file I am going to give you
- Follow sections 2.3, 2.5, 2.6, 3.1, and 3.4 of the brief for the terms, payment states, business rules, modules, and design patterns.
- Money must use exact decimal types, and balances must be computed from ledger entries.
- Keep it beginner-friendly 
-Don't put the model or design pattern in the file
-use the use cases 
-use plantuml

Output:
.puml file named use case diagram

#### Prompt 10
You have the files 
Role: You are a system analyst you are helping a student make a use case diagram

Context:   I am building the domain model for "PayLink", a Spring Boot bill-payment backend. My first use case diagram was unreadable: it is too wide for a pdf and the arrows were un orderd and actors all ove the place
constrains:
- The use case diagram must fit on one portrait page when rendered (taller than wide).
- use the example i gave you
- Keep it beginner-friendly 
-Don't put the model or design pattern in the file
-use the use cases 
-use plantuml

Output:
.puml file named use case diagram 

#### Prompt 11

Role: You are a Java developer who knows the GoF design patterns well and writes pattern notes for a student project.

Context: PayLink is a Spring Boot bill-payment backend. I am Mark Emad and own patterns 4 (Adapter and Factory) and 6 (Command) in `docs/patterns/README.md`. I attach the existing notes `state-payment.md`, `strategy-fees.md`, `chain-of-responsibility.md`, the `README.md` table, and the source files for `BillerAdapter`, `ElectroCoAdapter`, `AquaCoAdapter`, `TopUpNetAdapter`, `BillerAdapterFactory`, `RealBillerGateway`, `RetryCommand`, `StatusQueryRetry`, `PaymentUnknownListener`, and `RetryScheduler`.

Constraints:
- Match the exact structure of the existing notes: Problem, Code before, AI refactoring prompt, AI answer, Critique, Final code.
- Use the real package paths (`com.paylink.biller`, `com.paylink.payment.api`), not the old `expected: .../billerintegration`.
- Include at least 4 real risks in the critique (cache locality, callback secret, fallback by ServiceType, retry recording).
- Two separate files: `adapter-factory.md` and `command-retry.md`.

Output: the two Markdown files and the updated rows 4 and 6 of `docs/patterns/README.md`.

#### Prompt 12

Role: You are a Spring Boot and RabbitMQ engineer debugging a local Docker stack.

Context: The app fails on startup with `ShutdownSignalException: PRECONDITION_FAILED - inequivalent arg 'type' for exchange 'paylink.events.dlx': received 'topic' but current is 'fanout'` and then `NOT_FOUND - no queue 'reconciliation.settlement-file'`. I attach `BrokerConfiguration.java`, `BrokerTopology.java`, `ReconciliationConfiguration.java`, `ReconciliationRabbitListener.java`, `SettlementFileRabbitForwarder.java`, and `RabbitEventForwarder.java`.

Constraints:
- Explain why the queue is missing even after deleting it in `rabbitmqctl`.
- Choose one consistent topology instead of two, and say exactly which files to delete or change.
- Keep the event flow after transaction commit.
- Update the tests accordingly.

Output: the exact root cause, the files to change/delete, and updated test code.

#### Prompt 13

Role: You are a Spring Boot engineer finishing the event-driven Notifications module.

Context: `PaymentServiceImpl` publishes `PaymentCompleted` and `PaymentFailed` to RabbitMQ (`paylink.events` → `paylink.notifications`), but the Notifications module only has an in-memory `PaymentEventPublisher` and `InMemoryNotificationRepository`. There is no consumer of `paylink.notifications`, and `application.yml` has notification keys. I attach `NotificationConfig.java`, `NotificationService.java`, `Notification.java`, `NotificationRepository.java`, `NotificationTemplate.java`, `V6__integration_notifications_reconciliation.sql`, and `application.yml`.

Constraints:
- Consume `BrokerTopology.NOTIFICATIONS_QUEUE` and publish `notifications.domain.PaymentEvent` to the existing `PaymentEventPublisher`.
- Do not change the Payment module; fetch bill amount/total via `PaymentService.getPayment(id)` because common events lack `billAmount`.
- Add JDBC persistence and a Flyway migration that matches `Notification` (UUID id, message column).
- Add unit tests for the listener, repository, config, scheduler and mock sender.

Output: the new/updated Java classes, the SQL migration, `application.yml` block, and the tests.

#### Prompt 14

Role: You are a build and test engineer.

Context: After merging, CI fails because `application.yml` has a SnakeYAML `ScannerException` on line 36 (`default-requeue-rejected`), `pom.xml` has a duplicate `spring-boot-starter-amqp` dependency, `ReconciliationServiceImplBranchTest` calls a non-existent `ReconciliationReport.recordCount()`, and `ElectroCoMockControllerTest.payRejectsInvalidJsonAndSignature` expects 400 for `"{}"`. Also `biller` and `reconciliation` branch coverage is below 70%. I attach the error logs and the current test files.

Constraints:
- Fix the YAML by keeping one `rabbitmq.listener.simple` block and no tabs.
- Fix the POM duplication and keep all plugins.
- Fix the two failing tests without weakening assertions.
- Add tests for `SettlementFileParser`, `ReconciliationController`, `SpringRetryScheduler`, `RealBillerGateway`, `AquaCoAdapter`, `ElectroCoAdapter`, mock controllers, `MockFaultState`, and `Jdbc*` stores.
- Verify with `mvn clean verify`.

Output: corrected files and a list of newly added tests with expected coverage increase.

### Ahmed Hassan

The source records the first two requests as summaries. The wording below preserves what was available in the log.

#### Prompt 1

Draft my Payments-lead part from the supplied official PayLink brief: FR-10 through FR-18, with the listed priorities and Given/When/Then criteria, including the hard cases.

#### Prompt 2

Prepare the pay-bill and failed-payment-refund sequence diagrams from sections 2.2 and 2.7, and include short explanations I can study.

#### Prompt 3

Complete my remaining items; I will study later.

#### Prompt 4

Role: You are a Java developer adding one module to an existing Spring Boot 3.5 project on Java 21.

Context: PayLink is a bill-payment and wallet backend built by four students. My part is Payments: Payment
Processing, Fees and Commissions, and the Biller Catalog. Accounts and Fraud are already finished by a teammate, and
their tests pass. The migrations V3 and V4 already contain my tables, so the code has to match those columns exactly.

Constraints:
- Read CONTRIBUTING.md, docs/requirements.md (FR-6 to FR-9 are mine), docs/adr/0001 to 0004, especially ADR 0003 for
  the data ownership, docs/modules/accounts-and-fraud.md and docs/patterns/README.md first.
- Java only, no Python. Do not touch the accounts, fraud or common packages except to call their public API. Do not
  change a migration.
- Use the State pattern for the eight states of section 2.5 and the Strategy pattern for the four fees of section
  2.6. One package per module with api, application, domain, infrastructure and web, like the accounts module.
- Persist through JDBC stores with an in-memory version for the tests, like `JdbcWalletStore` and
  `InMemoryWalletStore`. Tests on in-memory storage in the same style, covering the nine transitions, each fee
  strategy, the idempotency replay, and the happy path plus one failure path of the flow.
- Do not push to GitHub.

Output: the new and changed files with their paths in the repository tree, and an honest report of what is done, what
is not, and what could not be verified.

#### Prompt 5

Extend the work to the whole checklist of issue #26 and to the documentation that belongs to me: the State and
Strategy notes in `docs/patterns/` written like `chain-of-responsibility.md`, the pattern table updated to point at
them, the OpenAPI description of my endpoints in the form the repository already uses, and two new rows in
`docs/prompt-log.md` for this phase. Still no change to a migration and nothing pushed to GitHub.



## Lessons about AI

We used AI at every stage (requirements, design, implementation, tests, CI, Docker and documentation)
and logged every prompt in `docs/prompt-log.md`. The final log has **36 entries**:
**21 from Phase 1** (requirements, diagrams, DevOps foundation) and **15 from Phase 2**
(implementation, patterns, broker integration, CI fixes and coverage).

### Where AI helped

- **Speed and structure.** AI produced a full first draft quickly in every stage: user stories
  with Given/When/Then (FR-1 to FR-28), PlantUML diagrams (class, ER, state, use case, sequence),
  a Spring Boot repository skeleton, Flyway migrations, unit tests and pattern notes in the
  repository style.
- **Pattern scaffolding.** In Phase 2, AI drafts for State, Strategy, Chain of Responsibility,
  Adapter/Factory, Observer and Command followed the GoF structure and matched the brief's
  section 2.5–2.6 rules. For example, `PaymentStateMachineTest` verifies all 64 state pairs and
  exactly 9 allowed transitions; `FeeStrategyTest` covers the 200.00 / 200.01 tier boundary.
- **Fast bug localisation.** In the broker failure (`PRECONDITION_FAILED` on
  `paylink.events.dlx`), the CI log + source files let DeepSeek identify the duplicate exchange
  type and missing `reconciliation.settlement-file` queue in one pass, and point to the
  duplicated reconciliation topology.
- **Test generation and coverage.** Targeted DeepSeek prompts produced tests that raised
  `biller` and `reconciliation` branch coverage above 70% (`SettlementFileParserTest`,
  `ReconciliationControllerTest`, `TopUpNetAdapterTest`, `BillerSettingsTest`,
  `ElectroCoMockControllerTest`, mock fault tests).

### Where AI failed

- **Hallucinated or stale project assumptions.** AI sometimes used wrong package paths
  (`billerintegration` instead of `com.paylink.biller`) and invented configuration details
  (a 10,000 EGP top-up maximum, fixed 10-minute inquiry validity) that were not in the brief.
  In the prompt log, **22 entries were “Fixed” and 7 were “Rejected / rejected in part”** —
  **29 of 36 entries (80.6%) required correction or rejection before use**.
- **Ignored hidden constraints.** In Phase 1, the first DevOps prompt skipped dot-files
  (`.gitignore`, `.dockerignore`, `.env.example`, `.github/`) and had to be fixed manually;
  the first use-case diagram was unreadable on a PDF page until a portrait-layout constraint
  was added (Gemini).
- **Broken integration assumptions.** In Phase 2, DeepSeek kept two parallel reconciliation
  topologies (`paylink.reconciliation` and `reconciliation.settlement-file`), two
  `MessageConverter` beans and a separate `SettlementFileRabbitForwarder`, and initially left
  Notifications with `InMemoryNotificationRepository` and no RabbitMQ consumer. These were
  only caught by reading the broker logs and checking the queue backlog.
- **Bad test assumptions.** AI wrote a test where a BASIC account paid 10,000 EGP, ignoring
  the 5,000 EGP daily limit; another test expected 400 for `"{}"` which is valid JSON.
  Both were caught by running the suite.
- **CI/Docker tool limits.** On Docker Hub rate limits (`429 Too Many Requests`), re-running
  did not help; the working fix was pulling base images from `public.ecr.aws`. AI also
  introduced a YAML formatting error and a duplicate `spring-boot-starter-amqp` dependency
  during merge fixes, both caught by `mvn verify` and `docker compose up`.

### Numbers by tool and phase

| Tool | Entries | Notes |
|---|---:|---|
| Claude (Sonnet 5.5) | 23 | Phase 1 and Ahmed Mansour / Mahmoud Sultan / early Mark Emad work |
| Instinct (Private Beta) | 5 | Ahmed Hassan — requirements, sequence diagrams, Payments module |
| DeepSeek | 4 | Mark Emad — Phase 2 patterns, broker integration, notifications, CI/coverage |
| ChatGPT (GPT-6) | 2 | Mahmoud Sultan — problem summary and FR-1–FR-9 stories |
| Gemini (3.8 Flash) | 2 | Mark Emad — use-case diagram layout |

| Verdict | Count | Share |
|---|---:|---:|
| Accepted as-is | 7 | 19.4% |
| Fixed before use | 22 | 61.1% |
| Rejected / rejected in part | 7 | 19.4% |

In Phase 2 alone (**15 entries**): **9 Claude** (Ahmed Mansour 5, Mahmoud Sultan 4),
**2 Instinct** (Ahmed Hassan), and **4 DeepSeek** (Mark Emad — 3 Fixed, 1 Rejected in part);
overall Phase 2 verdicts were **11 Fixed, 3 Rejected/rejected in part, 1 Accepted**.
The pattern is consistent across all tools: AI is very effective for structured first drafts
and repetitive code/test scaffolding, but every architectural, broker, persistence and
boundary-value decision needed verification against the brief, the SQL migrations, the
Docker logs and the test suite.s



