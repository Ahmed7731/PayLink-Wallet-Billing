# PayLink Phase 2: changes and hand-in

This ZIP is based on the team's latest upload, not the earlier repair ZIP. The team's ElectroCo v2 work, reconciliation listener, migrations and hard-case tests are included. **The Java code, tests, migrations, CI and Compose were not compiled or run.** Check the exact commit before using the report or demo.

| Brief requirement | Change and reason |
|---|---|
| FR-22, FR-23 and Phase 2 item 4: working Notifications through a broker | `NotificationRabbitListener` connects committed Completed and Failed payment events to the existing observer. Events include bill and total amounts; refusal messages use the biller's failure reason. `V10__notification_delivery.sql` and `JdbcNotificationRepository` preserve rendered messages and retries across restarts. Unknown and Refunded do not send SMS/push (A-30). Reconciliation's existing listener stays in place. |
| Hard cases 1 and 2: safe payment replay, plus a clear pending state | `PaymentServiceImpl` returns an existing result before re-checking a biller quote or inquiry expiry. `PaymentView` adds a status message for Unknown. Unexpected biller errors are logged without releasing funds while the result is uncertain. |
| FR-12 and FR-27: balanced postings and only one refund approval | `V11__biller_payable.sql` adds the biller payable wallet and entry type. Completion credits principal to that wallet. Refund decisions lock the request inside the transaction. The agreed policy (return principal plus fee without reversing commission) is unchanged. Existing ledger history is not rewritten. |
| Phase 2 items 1, 2 and 6: API proof, database and broker tests, CI | Added `scripts/smoke.py` to the hosted Compose job. It checks live OpenAPI, three mock billers, concurrent PostgreSQL wallet use, replay, SMS records and broker-driven reconciliation. AquaCo XML values are escaped. Compose now binds local ports to loopback and documents the embedded mocks. |
| Items 2, 3, 4, 6 and 8: accurate evidence and report | Fixed broken/stale pattern links and replaced the placeholder test matrix with real test names and limits. Removed an unsupported PostgreSQL pass claim from the quality analysis. Updated README, OpenAPI and deployment docs. Added the Phase 2 report draft, separate from the Phase 1 PDF. |
| Items 5, 7 and 10: ElectroCo v2, comparison, prompt log | Preserved the team's existing work. The report points to the v2 file list, deployment comparison and prompt log; add the real v2 PR/diff. The report counts 11 Phase 2 log entries, 10 with a fixed or rejected suggestion. |

## What to verify before submitting

1. Apply this ZIP as a reviewable diff on the team's existing branch, preserving real Git history. Do not replace `.git` or the original GitHub repo. Start with a fresh disposable database or a copy, never the team's only copy. V10 and V11 extend the latest team's V1 to V9 series; do not combine them with the same-numbered migrations from the earlier repair ZIP.
2. With Java 21 and Maven, run `mvn checkstyle:check` and `mvn verify`. Inspect Surefire and JaCoCo output. The brief asks for **above 70%** domain line coverage. Do not infer the result from the configured 70% gate.
3. Run `docker compose up -d --build`, then `bash scripts/health-check.sh` and `python3 scripts/smoke.py` from a clean disposable stack. The smoke test creates synthetic data and advances mock state; don't run it against a shared database. Check broker and app logs if it fails. Export `/v3/api-docs` into the repo if useful.
4. Confirm all eight hard cases against `docs/test-matrix.md`. For SMS outage and retry across a restart, the unit test is not enough. Use mock data, confirm four attempts and a final Undelivered state. Record actual NFR values when measured, not the targets. The k6 harness remains a placeholder.
5. Merge through the team's normal PR process. Confirm the main-branch Actions job deploys on an online `paylink-deploy` runner, and save the run URL and health result. Verify rollback on a disposable stack; it does not undo database migrations. Record actual red/green/refactor SHAs for three features from the team's Git history.
6. Fill the evidence gaps in `docs/report/phase-2-report.md` and export it to one PDF of at most 15 pages. The included PDF is a draft for review, not evidence of a passing build.

## Only the team can complete these submission steps

- Record the eight-minute demo: a bill payment through a mock, a failed payment refunded, and the pipeline deploying. Add its link to the report.
- Push the `final` tag on the exact verified commit. Upload the final PDF to the course page by Friday, 18 December. The TA grades the tag, not later commits.
- Confirm required repo access for the instructor/TAs and get ready for the individual lab discussion.

## Limits of this package

The demo still uses mock providers and does not enforce the team’s proposed token login/roles (A-03) or HMAC signing for TopUpNet (A-38). Use only localhost with synthetic data. No external card payment is made. The broker publisher has no durable outbox; delivery can be lost if RabbitMQ is unavailable at publish time. The notification retry scheduler is for one running app instance, not multiple replicas. No TDD history, coverage %, deployment result, load result, repository tag, video or upload was fabricated.
