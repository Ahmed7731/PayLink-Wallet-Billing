# Team Workflow (Phase 1)

- Never push directly to `main`.
- Each person works on a branch named after their task, for example `docs/stories-10-18`.
- Open a pull request when the work is ready; a teammate must review it before it merges to `main`.
- Phase 1 target: 28 user stories against the 25 required (FR-1 to FR-28).
- If AI wrote more than half of a change, name the AI tool in the commit message.
- Never commit passwords or real personal data.

## Work division

| Teammate | Role | Files |
|----------|------|-------|
| Teammate 1 | Requirements lead | docs/parts/summary-stakeholders.md, docs/parts/stories-1-9.md, docs/parts/ambiguities.md |
| Teammate 2 | Payments lead | docs/parts/stories-10-18.md, docs/design/seq-pay-bill.puml, docs/design/seq-refund.puml |
| Teammate 3 | Support/admin lead | docs/parts/stories-19-28.md, docs/design/usecase.puml |

Everyone also writes at least 2 prompt-log rows in a personal file
`docs/parts/prompt-log-<name>.md`, and the team merges them into
`docs/prompt-log.md`.
