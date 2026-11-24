# Prompt Log

Author: Mahmoud Sultan (Teammate 1, Requirements lead) · Phase 1 · Requirements pack

Rules: at least 5 entries in Phase 1, including 2 where the first AI answer was wrong and the prompt was improved. Be honest. Full prompts for each entry are listed below the table.

| Date | Author | Stage | Tool and model | Prompt | Summary of answer | Verdict (accepted, fixed, rejected) and why |
|------|--------|-------|----------------|--------|-------------------|---------------------------------------------|
| 2026-11-23 | Mahmoud Sultan | Requirements | ChatGPT (GPT-6) | See Prompt 1 below: initial and improved prompts for (a) the problem summary and stakeholders and (b) the user stories FR-1 to FR-9. | (a) A problem summary, scope, stakeholder table and confirmed business facts. (b) Nine user stories with Given/When/Then criteria. | Fixed: both initial prompts were too broad. (a) gave no traceability to the brief, so the improved prompt asked for source-only facts and regulators are now listed as indirect stakeholders. (b) did not protect the priorities or stop invented rules, so the improved prompt kept the exact FR IDs and priorities; I checked that FR-2 is Should and the rest are Must. |
| 2026-11-24 | Mahmoud Sultan | Requirements | Claude (Sonnet 5.5) | See Prompt 2 below: asked Claude to explain the brief, to write my four files, and to review them before upload. | An explanation of the brief, a first draft of my files, and a review that found a table broken by blank lines, decisions still pending, and stories too general to test. | Fixed: the first draft added rules the brief does not state (a 10,000 EGP top-up maximum, a fixed 10-minute inquiry validity). I removed the maximum and kept the 10 minutes as a labelled assumption. I checked the numbers against the brief myself. |

## Full prompts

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
