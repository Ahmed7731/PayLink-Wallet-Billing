# PayLink

Bill-payment and wallet backend (Java 21, Spring Boot, PostgreSQL).

## Run the system (needs only Docker)

```
git clone https://github.com/Ahmed7731/PayLink-Wallet-Billing.git
cd PayLink-Wallet-Billing && docker compose up --build
```

Then open:

- http://localhost:8080/api/health
- http://localhost:8080/actuator/health
- http://localhost:8080/swagger-ui.html (OpenAPI + interactive docs)

This is a localhost demo with simulated providers and no user authentication. Do not expose its ports or use real cards or personal data.

From a second terminal, run `python3 scripts/smoke.py` against a fresh disposable stack. See [verification and hand-in](CHANGES.md#what-to-verify-before-submitting).

Stop everything with `docker compose down` (add `-v` to also delete the database data).

## Run tests and lint (needs Java 21 and Maven)

```
mvn checkstyle:check
mvn verify
```

The coverage report is created in `target/site/jacoco/index.html`.

## Project structure

```
src/main/java/com/paylink/      application code
src/main/resources/db/migration database migrations (Flyway)
src/test/java/                  tests
config/checkstyle.xml           lint rules
docs/requirements.md            requirements pack (Markdown)
docs/requirements.pdf           requirements pack (PDF)
docs/design/                    PlantUML or Mermaid source files
docs/prompt-log.md              AI prompt log
.github/workflows/ci.yml        CI pipeline
```

## Team workflow

- Never push directly to `main`.
- One branch per task, for example `docs/requirements`.
- Open a pull request; another teammate must review it before merge.
- If AI wrote more than half of a change, name the AI tool in the commit message.
- Never commit passwords or real personal data.
