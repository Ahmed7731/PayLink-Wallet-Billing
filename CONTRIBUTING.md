# Team Workflow (Phase 1)

- Do not push directly to `main`.
- Work on a branch for each task. Use a clear name such as `docs/stories-10-18` or `design/use-case-diagram`.
- Open a pull request when the work is ready. A teammate must review it before it is merged into `main`.
- Phase 1 includes 28 user stories (FR-1 to FR-28), the requirements pack, design diagrams, the DevOps foundation, and the merged prompt log.
- If AI wrote more than half of a change, name the AI tool in the commit message.
- Never commit passwords, secrets, or real personal data.

## Work Division

| Teammate | Role | Main responsibilities and files |
|----------|------|---------------------------------|
| Ahmed Mansour | Quality and DevOps lead | Repository foundation, Docker and CI; class diagram (`docs/design/class.puml`), ER diagram (`docs/design/er.puml`), payment state diagram (`docs/design/state-payment.puml`), non-functional requirements (`docs/parts/nfr.md`), final integration, and requirements PDF. |
| Mahmoud Sultan | Requirements and product lead | Problem summary and stakeholders (`docs/parts/summary-stakeholders.md`), stories FR-1 to FR-9 (`docs/parts/stories-1-9.md`), and ambiguities and decisions (`docs/parts/ambiguities.md`). |
| Ahmed Hassan | Payments lead | Stories FR-10 to FR-18 (`docs/parts/stories-10-18.md`), pay-bill and failed-payment-refund sequence diagrams (`docs/design/seq-pay-bill.puml`, `docs/design/seq-refund.puml`), and payments review. |
| Mark Emad | Use-Case and Support Lead | Stories FR-19 to FR-28 (`docs/parts/stories-19-28.md`), use cases (`docs/parts/use-cases.md`), and use-case diagram (`docs/design/usecase.puml`). |

## Shared Deliverables

- Keep the consolidated requirements in `docs/requirements.md` and its submission PDF in `docs/requirements.pdf`.
- Each teammate contributes at least two entries to `docs/prompt-log.md`. Keep the summary table and corresponding full prompts in the format already used in that file.
- Make sure the diagrams and requirements agree before merging changes.
