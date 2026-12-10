# BriefReady

**Turn ambiguous client requests into evidence-backed, reviewable project briefs.**

[Live application](https://briefready-9t5f.onrender.com/) · [Application CI](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48455731285) · [Security checks](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48455731258) · [Public release verification](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48455731174)

Built by **Team TechGaint** for CodeElitePune — Round 2.

![BriefReady landing page](docs/screenshots/landing.png)

## What it does

BriefReady separates explicit requirements from vague wording, conflicting commitments and missing decisions. It preserves the original request, helps teams ask the right client questions, and produces an editable brief and deliverables checklist.

| Capability | Engineering approach |
| --- | --- |
| **EvidenceLock** | Exact source quotations and validated UTF-16 offsets; AI cannot invent source excerpts. |
| **ScopeConflict** | Deterministic contradiction checks, normalized quantity and duration comparisons, and optional AI conflict suggestions. |
| **DecisionGate** | Prioritized open decisions for budget, schedule, acceptance, approver and dependencies. Human review is always required. |
| **Clarification loop** | Review client answers, validate relevance, explicitly resolve supported conflicts and preserve original evidence. |
| **Review and export** | Editable findings, client questions, checklists, clipboard, TXT, Word-compatible RTF, Markdown, JSON, CSV and browser PDF printing. |

[Round 2 requirement traceability and judge walkthrough](docs/round-2-compliance.md)

## Judge walkthrough (2 minutes)

1. Open the live application and use the guest workspace — no account required.
2. Paste the example below, generate a review, and inspect the source-linked conflict and decision ledger.
3. Add a client clarification, review the findings and export the brief.
4. Optionally sign in to save revisions and invite a registered reviewer.

## Architecture

```mermaid
flowchart TD
    U["Client request / reviewer"] --> UI["React + TypeScript workspace"]
    UI -->|"HTTPS JSON · explicit AI consent"| API["Spring Boot REST API"]
    subgraph BE["Java 21 backend · single application service"]
        API --> G["Request validation · rate and concurrency limits"]
        G --> S["Source segmentation · exact quote offsets"]
        S --> R["Deterministic requirement and conflict rules"]
        S --> C{"AI opted in and available?"}
        C -->|Yes| P["Two independent classification passes"]
        P <-->|"Bounded HTTPS calls"| L["Groq API"]
        P --> V["Validate schema and source IDs"]
        V -->|Valid| M["Merge reviewed labels and conflict candidates"]
        V -->|Failure| R
        C -->|No| R
        R --> E["EvidenceLock · ScopeConflict"]
        M --> E
        E --> D["DecisionGate · clarification validation"]
        D --> B["Structured brief + evidence + questions"]
    end
    B --> UI
    API --> A["Account and project authorization"]
    A --> DB[("PostgreSQL · projects, revisions, sessions, reviewer decisions")]
    UI --> X["Human review · checklist · local exports"]
```

The backend owns evidence and validation; Groq supplies classification labels, not rewritten requirements. Local rule-based review remains available without a provider key. The React build is served by the Spring Boot application in a single Docker container on Render. Guest review requires neither a database nor login. Optional authenticated workspaces use PostgreSQL for projects, versions, sessions and reviewer decisions.

**Stack:** Java 21, Spring Boot 4.1.3, Jackson, React 19, TypeScript, Vite, Groq (GPT-OSS), Docker, GitHub Actions.

## See the result

**Example input**

> The app must include a contact form. Make it modern. The app must include login. The app must not include login.

**Actual generated review**

- Confirmed requirement and deliverable: contact form.
- Ambiguous wording: “Make it modern.”
- Conflict: login is both required and prohibited.
- Open decisions: budget, delivery date, acceptance criteria and final approver.
- DecisionGate: **Needs clarification** — not approval to start work.

![Generated review showing confirmed contact form, conflicting login scope, four open decisions and highlighted source evidence](docs/screenshots/review-result.png)

<details>
<summary>Mobile workspace screenshot</summary>

<img src="docs/screenshots/mobile.png" alt="BriefReady responsive mobile workspace with editable input and generated findings" width="320">

</details>

The six screenshots are genuine automated browser captures from verified application revision `d262692`, using synthetic requests. The authenticated dialog uses a simulated API fixture; live database acceptance is verified separately. Images are permanently stored in this repository. The landing page includes a clearly labeled illustrative preview; the result screenshot shows actual rule-based output.

<details>
<summary>Additional product screenshots — decision ledger, revision comparison and workspace dialog</summary>

![Decision ledger and risk explanations](docs/screenshots/decision-ledger.png)

![Source-linked review comparison](docs/screenshots/revision-history.png)

![Authenticated workspace confirmation dialog using synthetic test data](docs/screenshots/authenticated-dialog.png)

</details>

## Run locally

**Prerequisites:** Java 21, Maven 3.9+, Node.js 22.12+ and npm.

```bash
git clone https://github.com/Pavan3030-pr/BriefReady.git
cd BriefReady

# Terminal 1: API
cd backend
mvn spring-boot:run
```

```bash
# Terminal 2: from the repository root
cd frontend
npm ci
npm run dev
```

Open [http://localhost:5173](http://localhost:5173). Vite proxies API calls to port 8080.

### Docker

```bash
docker build -t briefready .
docker run --rm -p 8080:8080 briefready
```

Open [http://localhost:8080](http://localhost:8080).

**Optional AI:** set `GROQ_API_KEY` in the backend environment only before launching. The default model is `openai/gpt-oss-120b` (also supports `openai/gpt-oss-20b`). For Docker, pass the existing environment variable with `-e GROQ_API_KEY` before the image name. Users must opt in to external review.

## API

| Endpoint | Purpose |
| --- | --- |
| `GET /api/v1/health` | Health, AI configuration status and release contract |
| `POST /api/v1/briefs` | Generate or revalidate a structured brief |

```bash
curl -s http://localhost:8080/api/v1/briefs \
  -H 'Content-Type: application/json' \
  -d '{"request":"Build a contact form. Make it modern.","allowExternalAi":false}'
```

Returns original request, confirmed requirements, ambiguities, conflicts, decision ledger, deliverables, proposed acceptance checks, client questions and source evidence. Optional clarification, resolution, conflict-choice and criterion-link fields support reviewer-controlled reanalysis. Inputs are limited to 12,000 request characters, 6,000 clarification characters and 200 excerpts.

## Authenticated workspace

Enable optional persistence with `BRIEFREADY_PROJECTS_ENABLED=true`, `BRIEFREADY_PROJECTS_JDBC_URL`, `BRIEFREADY_PROJECTS_USERNAME` and `BRIEFREADY_PROJECTS_PASSWORD` in the backend environment. Set `BRIEFREADY_ACCOUNTS_REGISTRATION_ENABLED=true` to allow registration. Never commit credentials. The production deployment uses a dedicated `briefready` schema in a shared PostgreSQL database; schema separation is not separate credential isolation. The current free database expires December 21, 2026; migrate or renew before expiration. Password rotation revokes existing sessions; permanent account deletion removes owned projects and account access. Account recovery and email verification are not provided.

Owners can save, archive, restore and delete projects, inspect revision history and invite registered reviewers. Reviewers can submit revision-specific decisions without owner edit permissions. [Live workspace acceptance evidence](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48455731174) covers authenticated CRUD, stale writes, cross-account isolation, reviewer approvals, revocation, permanent account deletion and deleted-account login rejection.

## Verification

| Latest release gate | Evidence |
| --- | --- |
| Application, browser and container CI | [Passed](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48455731285) |
| Configured security checks | [Passed](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48455731258) |
| PostgreSQL integration and authenticated performance | [Passed](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48455731267) |
| Production acceptance and live AI | [Passed](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48455731174) |


Verified deployed application revision: [`d262692`](https://github.com/Pavan3030-pr/BriefReady/commit/d262692e96d89f49b80bf52026c92c9556c8c26a) · December 10, 2026. All four workflows passed for this revision. Production acceptance evidence: [run 48455731174](https://github.com/Pavan3030-pr/BriefReady/actions/runs/48455731174).

The numerical benchmarks below are historical measurements from the earlier release, not fresh measurements of the current revision.

| Check | Measured result |
| --- | ---: |
| Backend regression tests (Dec 9 CI) | 148/148 |
| Labeled synthetic scenarios | 150/150 |
| Requirement and deliverable F1 on labeled suites | 1.00 |
| Evidence integrity errors on labeled and live suites | 0 |
| Automated accessibility states (3 browser engines) | 30/30 |
| Sustained local reviews (512 MiB, 1 CPU) | 120/120 |
| Sustained local p95 latency | 597.34 ms |
| Public HTTPS acceptance + risk contract | 11/11 |
| Live Groq evaluation | 6/6 |
| Live Groq median response | 1.87 s |
| Configured high/critical security scans | Passed |

```bash
mvn -B -f backend/pom.xml verify
(cd frontend && npm ci && npm run build)
```

The complete CI pipeline additionally runs browser, accessibility, container, security and bounded-load checks. See [GitHub Actions](https://github.com/Pavan3030-pr/BriefReady/actions) and the [evaluation datasets](evaluation/).

## Security and scope

The API enforces strict JSON validation, bounded bodies, no-store responses, restrictive security headers and rate/concurrency limits. Provider calls use explicit consent, strict schema validation, deadlines, bounded retries and outage cooldown. Guest drafts remain in browser session memory. Signed-in users can explicitly save projects or enable autosave; saved source and review state are persisted in PostgreSQL and accessible to authorized users. Avoid confidential material when opting into Groq; provider retention is subject to its own data controls.

BriefReady is decision support, not contractual approval. Conservative rules and model agreement cannot establish complete semantic correctness. The measured tests use synthetic inputs and bounded local resources, not an independent penetration test, full accessibility certification or production SLA. Free hosting may cold-start, and provider quotas apply.

## Repository layout

```text
backend/      Spring Boot API and review engine
frontend/     React workspace and browser tests
evaluation/   Labeled regression and challenge suites
scripts/      Release, evaluation and performance verification
docs/         Application screenshots
.github/      CI, security and public verification workflows
```

### Source recovery
The workspace supports explicit portable JSON source checkpoints. Save the original request and client answers, reopen the file to preview, then restore and generate a fresh review. The file contains private source text, not generated findings, reviewer edits or AI consent. Restoring clears previous findings and selections and turns external AI off. The checkpoint operation itself does not upload data or use automatic local storage; authenticated project saving is a separate feature.

### Review comparison
Up to eight successful generated reviews are retained in session memory for exact source-linked finding comparison. Changes are grouped as added or removed confirmed requirements, ambiguities, deliverables and conflict witnesses; the comparison includes generation mode and decision-gate state. This is not semantic equivalence, approval history or persistent storage. Reviewer edits are excluded, and replacing or resetting the project clears history.

### Operations
Render's service logs include privacy-safe `review_metrics` cumulative summaries at most once per minute on completed review traffic. Counters cover canonical POST outcomes, local/AI/fallback results, active and peak requests (including rejected requests while processing), and disjoint successful-response latency buckets. No client text, addresses, credentials or per-user labels are collected by diagnostics. Counters reset on instance restart; no public metrics endpoint, persistent monitoring store or alerting service is added. Use Render logs and the public acceptance workflow for release diagnosis. These counters are not a production SLO or continuous uptime monitor.


### Decision risk and production evidence

The decision ledger prioritizes conflicts and unresolved decisions and distinguishes explicit blockers from ordinary dependencies. Each item exposes a deterministic 0–100 heuristic risk score and explanation; the score is not a probability or approval recommendation. The UI and text exports preserve this distinction. Browser regression checks cover score bounds, accessible meter labels, responsive reflow and exported explanations.

On December 9, 2026, the public production acceptance workflow passed security-header, consent, evidence, conflict-resolution, risk-contract and live AI checks. Ten sequential warm synthetic rule-based requests succeeded (median 287.64 ms, maximum 826.04 ms). These observations exclude cold-start and AI latency and do not establish a production SLA or concurrent capacity. See the linked workflow artifacts for reproducible evidence.
