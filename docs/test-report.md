# Test and coverage report

PayLink, Phase 2. Filled in from the pipeline run on `feature-integration-tests` (to be refreshed on the `final` tag once all team branches are merged).

| Item | Value | Source |
|---|---|---|
| Commit and tag | `99d9665` (pre-final, `feature-integration-tests`) | `git rev-parse --short HEAD` |
| Pipeline run | GitHub Actions CI `#265` (passed) | GitHub, Actions |
| Tests run, passed, failed | 200 run, 200 passed, 0 failed, 0 skipped | Actions run log |
| Line coverage of domain classes | 95.60% (239/250 lines across `*.domain`; 89.25% overall — 1,892/2,120 lines) | Job summary and the `jacoco-report` artifact |
| Rule | at least 70% (passed) | `pom.xml`, execution `coverage-check` |

Domain package line coverage breakdown:
- `com.paylink.accounts.domain`: 100.00% (10/10)
- `com.paylink.billercatalog.domain`: 100.00% (3/3)
- `com.paylink.notifications.domain`: 97.84% (136/139)
- `com.paylink.payment.domain`: 93.10% (54/58)
- `com.paylink.fees.domain`: 90.00% (36/40)

## Hard cases

| # | Test class | Result in CI |
|---|---|---|
| 1 | `HardCase1DuplicatePaymentTest` | Passed |
| 2 | `HardCase2BillerTimeoutTest` | Passed |
| 3 | `HardCase3BillerRefusalTest` | Passed |
| 4 | `HardCase4ConcurrentWalletTest` | Passed |
| 5 | `HardCase5SmsDownTest` (and `HardCase5SmsDownEndToEndTest`) | Passed |
| 6 | `HardCase6DuplicateCallbackTest` | Passed |
| 7 | `HardCase7ReconciliationTest` | Pending (not yet merged on this branch) |
| 8 | `HardCase8NewBillerTest` | Pending (not yet merged on this branch) |

## Load test (NFR-2)

| Item | Value |
|---|---|
| Date, laptop (CPU, memory) | Pending (to be run after final team merge) |
| Rate reached (payments per second) | Pending |
| Duration | 60 seconds |
| Error rate | Pending |
| Total payments | Pending |
| Bottleneck found, if the target was missed | Pending |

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
