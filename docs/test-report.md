# Test and coverage evidence

Use the exact commit that will carry `final`. Nothing from the submission repair was executed before handoff.

| Evidence | Put the observed result here |
|---|---|
| Commit SHA and Actions run URL | Pending final run |
| Unit/integration tests run, failed, skipped | Pending Surefire artifact |
| Domain line coverage (brief requires above 70%) | Pending JaCoCo artifact or CI job summary |
| Live API operation count, Compose smoke and deploy | Pending Docker and main deploy jobs |
| Load throughput, duration, errors and machine details | Not measured in this package |

See [test matrix](test-matrix.md) for real test class names. Record each of the eight results, including the tests
that use fake or in-memory storage. A green Health check or an in-memory test is not proof of a live PostgreSQL case.

## TDD evidence

Find the actual red, green and refactor SHAs in the team's GitHub history. Candidate cycles from the prior project
notes are wallet never-negative, notification retry and email channel. Use only cycles the history supports.

| Feature | Test first (red SHA) | Implementation (green SHA) | Cleanup (refactor SHA) |
|---|---|---|---|
| Wallet never-negative | Pending | Pending | Pending |
| Notification retry | Pending | Pending | Pending |
| Email channel (confirm) | Pending | Pending | Pending |

## NFR evidence

Use `docs/parts/nfr.md` for targets and record observed values for correctness, performance, resilience,
modifiability, auditability and testability. Mark unmeasured targets clearly. `tests/load` is a starting point,
not a run result or a complete current load harness.
