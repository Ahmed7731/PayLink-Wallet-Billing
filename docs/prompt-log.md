# Prompt Log

Rules: at least 5 entries in Phase 1, including 2 where the first AI answer was wrong and the prompt was improved. Be honest. Full prompts for each entry are listed below the table.

| Date | Author | Stage | Tool and model | Prompt | Summary of answer | Verdict (accepted, fixed, rejected) and why |
|------|--------|-------|----------------|--------|-------------------|---------------------------------------------|
| 2026-11-21 | Ahmed Mansour | DevOps foundation | Claude (Sonnet 5.5) | See Prompt 1 below: structured request for a Spring Boot repo foundation with Docker, compose and CI files. | A zip with a Spring Boot app, Dockerfile, docker-compose.yml, CI workflow, README and upload steps. | Fixed: the AI warned that the .github folder might not upload, but did not say that .gitignore, .dockerignore and .env.example would also be skipped because they are hidden files. I found them missing in the repo and created them manually with Add file > Create new file. |
| 2026-11-21 | Ahmed Mansour | DevOps foundation | Claude (Sonnet 5.5) | See Prompt 2 below: improved prompt that lists the hidden dot-files. | A file list marked upload or create manually, full file contents. | Accepted: the answer now marks every dot-file as create manually. |
| 2026-11-24 | Ahmed Mansour | Design and requirements | Claude (Sonnet 5.5) | See Prompt 3 below: first structured request for the class diagram, ER diagram, payment state diagram and non-functional requirements. | Four files: class.puml, er.puml, state-payment.puml and nfr.md. The state diagram matched the 9 transitions in section 2.5 of the brief. | Fixed: the first class diagram drew all 8 module packages side by side and was far too wide to read on a PDF page. It was found by rendering the file with PlantUML, and the AI rebuilt it as a taller, more compact diagram. |
| 2026-11-24 | Ahmed Mansour | Design | Claude (Sonnet 5.5) | See Prompt 4 below: improved prompt that requires a readable page, defined types and the same attributes as the ER diagram. | A list of differences between the class diagram and the ER diagram, and corrected files. | Fixed: the compact class diagram had dropped more than 30 attributes that exist as ER columns, used different names in two places (actor/entity against actor_type/entity_type, key/value against setting_key/setting_value), and used two classes that were never defined (Quote and FraudResult). The classes now match the ER columns and both classes are defined. |
| 2026-11-24 | Ahmed Mansour | Design | Claude (Sonnet 5.5) | See Prompt 5 below: review of the ER diagram for data integrity and requirement coverage. | A list of integrity problems with the exact fix for each. | Fixed: five one-to-one links had no unique constraint (wallet, hold, commission, fee_rule, idempotency_record), the idempotency key was not unique per account, the Account to Wallet relationship pointed the wrong way (system wallets have no account), and FR-4 top-up source (card or agent cash) was not stored. I checked each one against the brief and added the unique markers, the corrected relationship and the top_up_source column. |
| 2026-11-24 | Ahmed Mansour | Requirements | Claude (Sonnet 5.5) | See Prompt 6 below: review of the non-functional requirements for vague wording and measurability. | A list of vague items with fixes and a corrected nfr.md. | Fixed: NFR-5 said "matching audit_log row" without saying what a match is, so I defined it as entity_type equal to the table name and entity_id equal to the row id. Accepted: the other 7 requirements each have a number, a way to measure it and an expected result, and the table renders with the same number of columns in every row. |

## Full prompts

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
