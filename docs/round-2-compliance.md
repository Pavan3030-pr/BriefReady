# CodeElitePune Round 2 — submission evidence

Team TechGaint · BriefReady

- [Public application](https://briefready-9t5f.onrender.com/)
- [Source repository](https://github.com/Pavan3030-pr/BriefReady)
- [Verified application revision](https://github.com/Pavan3030-pr/BriefReady/commit/3d135375bcc8afb2d8157462a7314713966eadc1)
- [Latest application CI: passed](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48331607439)
- [Security](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48331607196)
- [Public acceptance and performance evidence](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48330727237)

## Core requirement traceability

| Requirement | Implementation / evidence |
| --- | --- |
| Paste informal client request | React workspace; browser journey |
| Separate confirmed, unclear and missing decisions | Review engine and DecisionGate; backend regression suite |
| Quote original source | EvidenceLock exact UTF-16 offsets; public evidence assertions |
| Deliverables checklist | Confirmed scope and human-editable checklist; browser journey |
| Client questions | Prioritized clarification prompts; ClientQuestionsTest |
| Editable and copyable brief | Workspace editing and clipboard/TXT/RTF/Markdown/JSON/CSV/print exports; browser regression |
| Independently usable public application | Anonymous HTTPS acceptance; no login required |

## Judge walkthrough

Open the public application, paste: "The app must include a contact form. Make it modern. The app must include login. The app must not include login." Generate a review with external AI off. Inspect the confirmed contact form, vague wording, login contradiction and missing decisions. Review original quotations, edit the draft and copy/export the result. Optionally enable AI using synthetic text only.

## Implementation changes from the plan

The original EvidenceLock, ScopeConflict and DecisionGate concepts remain. The implementation adds explicit conflict resolution, criterion linking, two-pass optional AI classification with deterministic fallback, source checkpoints, session review comparison and explainable heuristic decision risk. The architecture uses a stateless Java/Spring Boot service with React/TypeScript with optional PostgreSQL-backed authenticated workspaces; guest review requires neither login nor database. See README for architecture and privacy boundaries.

## Additional implemented and production-tested capabilities

| Capability | Acceptance evidence |
| --- | --- |
| Account authentication and session revocation | Live registration, login and logout |
| Saved projects and version history | Live create, update, read, history and delete |
| Optimistic concurrency | Stale update rejected |
| Reviewer collaboration | Invitation, inbox, revision approval and revocation |
| Account isolation | Cross-account read and write rejected |

[Production acceptance run](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48330727237).

### Extended judge walkthrough

Use synthetic data only. Register and sign in through Saved projects, create a project, save a revised request and inspect its history. With a second registered account, invite that reviewer, submit a revision-specific decision from the reviewer inbox, inspect the decision as owner and revoke access. Delete the test project and sign out. Guest review remains available without registration.

### Operational boundaries

The free PostgreSQL instance expires December 21, 2026. The dedicated schema shares database credentials with another application; this is not credential isolation. Account recovery and email verification are absent. Automated acceptance is not independent penetration testing or a production SLA.

## Proposed Round 3 improvements

1. Semantic contradiction evaluation: build an independently labeled holdout of paraphrases, negation and cross-sentence dependencies; measure critical-issue recall and false positives before enabling new rules.
2. Reviewer-controlled change approval: extend the implemented versioned reviewer decisions with configurable approval policies, richer change diffs and retention controls.
3. Measured workflow efficiency: conduct timed human review comparisons against manual brief preparation, record correction rates and usability outcomes, and improve the highest-friction steps.

These are proposed future improvements, not completed features. No human time-saving claim or production SLA is asserted. The updated submission PDF and manual visual review remain separate submission tasks.

## M25 acceptance contract

The deployment smoke test now exercises the original guest journey, exact numeric conflict blocking, explicitly linked clarification, confirmed-only deliverables and the human-review gate. CI also runs browser editing, checklist and copy/export tests and the labeled evaluation suites. These are executable checks, not substitutes for a human usability study.

| Original plan target | Evidence / acceptance |
| --- | --- |
| At least 50 labeled requests | Count the regression suite in the CI evaluation artifact |
| 100% quote traceability | Zero evidence integrity errors required by evaluator |
| At least 95% confirmed precision | Read measured precision and denominator in evaluation artifact |
| At least 90% critical-issue recall | Separate positive-label recall for ambiguity excerpts, minimum conflict counts and open/conflicting decision IDs; regression gate requires at least 90% in each category and overall. See CI artifact. |
| At least 50% preparation time reduction | Not measured; requires timed manual comparison |
| At least 90% human workflow success | Not measured; automated browser checks are not human success rates |
| 6–10 interviews | No verified interview evidence available |

Submission gate: public guest link, public source repository, updated PDF, completed features, technology and implementation details, changes from plan, and three proposed Round 3 improvements. Verify anonymous access to the final PDF separately. Do not claim unmeasured outcomes.

Critical-issue labels are maintainer-authored synthetic cases, not an independent human holdout. Conflict counts measure minimum-count detection, not exact conflict-pair recall. Unlabeled issues are not negatives; this metric does not measure critical-issue precision. Human study and final PDF remain separate acceptance items.
