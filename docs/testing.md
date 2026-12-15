# Testing and coverage

## Run

```
mvn verify
```

This compiles, runs all tests, writes the JaCoCo report to `target/site/jacoco/index.html` and fails if
line coverage of the domain classes is below 70%. The same command runs in the pipeline on every push.

## What "domain logic" means for the 70% rule

Every class in a package named `domain`, for example `com.paylink.notifications.domain`. Controllers,
configuration and database adapters are not counted. Each module keeps its business rules in its own
`domain` package so the rule measures the same thing for everyone.

## Test kinds

| Kind | Where | Needs |
|---|---|---|
| Unit tests | next to the code, no Spring, no database | nothing |
| API and database integration tests | `src/test/java/.../integration` | a running PostgreSQL (for example Testcontainers) |
| Hard case tests | `src/test/java/com/paylink/hardcases` | see `docs/test-matrix.md` |
| Load test | `tests/load` | k6 and the running stack, see `tests/load/README.md` |

## TDD evidence

For each TDD feature the history shows three commits in this order: a failing test (red), the code
that makes it pass (green), and a cleanup (refactor). Show it with:

```
git log --oneline --reverse --grep="red\|green\|refactor"
```

## Measured numbers

The final numbers (tests passed, coverage, load test) are copied into the report from the pipeline run
of the `final` tag. Do not write a number that no pipeline run shows.
