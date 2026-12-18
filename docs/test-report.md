# Test and coverage report

PayLink, Phase 2. Filled in from the pipeline run of the `final` tag.

| Item | Value | Source |
|---|---|---|
| Commit and tag | | `git rev-parse --short final` |
| Pipeline run | | GitHub, Actions |
| Tests run, passed, failed | | Actions run log |
| Line coverage of domain classes | | Job summary and the `jacoco-report` artifact |
| Rule | at least 70% | `pom.xml`, execution `coverage-check` |

## Hard cases

| # | Test class | Result in CI |
|---|---|---|
| 1 | `HardCase1DuplicatePaymentTest` | |
| 2 | `HardCase2BillerTimeoutTest` | |
| 3 | `HardCase3BillerRefusalTest` | |
| 4 | `HardCase4ConcurrentWalletTest` | |
| 5 | `HardCase5SmsDownTest` (and the end-to-end version) | |
| 6 | `HardCase6DuplicateCallbackTest` | |
| 7 | `HardCase7ReconciliationTest` | |
| 8 | `HardCase8NewBillerTest` | |

## Load test (NFR-2)

| Item | Value |
|---|---|
| Date, laptop (CPU, memory) | |
| Rate reached (payments per second) | |
| Duration | 60 seconds |
| Error rate | |
| Total payments | |
| Bottleneck found, if the target was missed | |

## TDD evidence: notification retry

| Step | Commit message |
|---|---|
| Red | `test: retry failed notifications 3 times, hard case 5 (red)` |
| Green | `feat: retry failed notifications up to 3 times, then mark undelivered (green)` |
| Refactor | `refactor: move retry count and delay into RetryPolicy` |

Email channel (three commits):

| Step | Commit message |
|---|---|
| Red | `test: send an email notification when an email provider is configured (red)` |
| Green | `feat: send an email notification when an email provider is configured (green)` |
| Refactor | `refactor: work out the channels once in the constructor` |

A further cycle covers a replayed payment event: `test: a replayed payment event must not notify twice (red)`, then `fix: ignore a replayed payment event (green)`.
