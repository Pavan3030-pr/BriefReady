# BriefReady
Source-grounded client brief review — Team TechGaint, CodeElitePune Round 2.

## Demo and review workflow

- Public app: https://briefready-9t5f.onrender.com/
- Open workspace, paste a client request or load the example, generate a review, inspect source evidence and client questions, then add clarifications and explicitly link validated answers. Copy or export the reviewed brief.
- Local mode needs no external AI. External review is optional; the backend alone holds the provider key.
- CI: https://github.com/Pavan3030-pr/BriefReady/actions

## M1–M2
Java 21 / Spring Boot, React / TypeScript, versioned REST API and CI. No database, login or external dependency required for local rule-based mode.

- EvidenceLock: server-owned exact excerpts and UTF-16 offsets into original request or clarification. AI labels only known excerpt IDs; invalid results fall back. Evidence proves origin, not semantic correctness.
- ScopeConflict: deterministic opposite-modal clauses, matching-subject page/screen/module/report/section counts, ISO deadline and named approver checks, plus AI-proposed conflict pairs are flagged for human review; conflicting excerpts cannot enter confirmed deliverables.
- DecisionGate: unresolved ambiguity, conflict and decision prompts block readiness. Even apparently complete briefs require human review.
- Confirmed-only deliverables, client questions, editable/copyable draft and clarification reanalysis. Rule-based extraction is conservative; it cannot detect every ambiguity or contradiction. Prior vague excerpts remain reviewable unless explicitly linked by a human to a clear clarification excerpt. Both source excerpts are preserved; conflicts cannot be dismissed through this link.

## Local development
Java 21, Maven 3.9+, Node 22.12+ and npm.

Terminal 1: `cd backend && mvn spring-boot:run`

Terminal 2: `cd frontend && npm install && npm run dev`

Open http://localhost:5173. Vite proxies /api to 8080.

### Optional AI
Set `GROQ_API_KEY` in the backend environment only. `GROQ_MODEL` defaults to `openai/gpt-oss-120b`; `openai/gpt-oss-20b` is also supported. Groq strict JSON schema constrains output; the server independently validates evidence IDs and preserves source excerpts. Users opt in before sending text externally. Requests disable storage; consult Groq account data controls and avoid confidential material. Use a free-tier Groq account; account quota and billing are controlled by Groq. No automatic alternative paid provider, and deterministic fallback on errors. No keys in frontend, logs or repository.

## Verify and package
```sh
(cd frontend && npm install && npm run build)
mkdir -p backend/target/classes/static
cp -R frontend/dist/. backend/target/classes/static/
(cd backend && mvn -B verify)
java -jar backend/target/briefready-0.1.0.jar
```
Open http://localhost:8080. PORT overrides the server port. Build frontend before Maven packaging; do not clean after copying the assets.

## API
GET /api/v1/health — status and whether AI is configured (not a live provider check).
POST /api/v1/briefs with {"request":"Client request text","clarification":"optional client answers","allowExternalAi":false}. Request nonblank max 12000 chars; clarification max 6000 chars. Response contains original request, clarification, confirmed requirements, ambiguities, missing decisions, deliverables, deliverable evidence, questions, conflicts, decision gate, generation mode and note. Optional resolutions: [{"requestStart":0,"clarificationStart":0}] links original ambiguous excerpts to explicit clarification excerpts by UTF-16 offsets after human review. Unusable links remain unresolved. The API reports resolvedAmbiguities. Invalid JSON/input returns 400. No server-side request persistence. No claim of final approval or production security.

## M3 — frontend
Original light-theme product landing page at /, review workspace at /#workspace (no router dependency or extra hosting rewrite). Editable requirement, ambiguity, deliverable, question and decision fields; immutable source excerpts; source highlighting; deliverable checkboxes; explicit human-linked clarification; full brief copy, text/RTF download and native PDF printing. Reviewer edits are marked unverified and separated from confirmed exports; generated readiness requires review after edits; copy/download are disabled when source text has changed until regeneration. Evidence selection moves focus to the source inspector. Browser acceptance tests run against the packaged application in CI and record desktop/mobile screenshots. All draft state is session memory only and resets on reload. The landing preview is clearly labeled illustrative, not a live response.

## M4 — public deployment
The same-origin app supports a Docker build and a Render blueprint (free service availability and account requirements must be verified). Build locally: `docker build -t briefready .`; run: `docker run --rm -p 8080:8080 -e GROQ_API_KEY briefready` (omit the variable for local review).
A bounded request-body filter, per-client in-memory fixed-window limit, cross-site fetch rejection, no-store API responses and restrictive security headers protect the public review endpoint. The default limit is 60 reviews/minute per remote peer. If a reverse proxy makes all visitors share one peer, adjust the limit or enable BRIEFREADY_TRUST_FORWARDED only where the ingress overwrites X-Forwarded-For and direct access is blocked. The limiter is not distributed DDoS protection. No client text is persisted by the application. Configure HTTPS on the hosting ingress. Browser tests verify the complete core workflow and produce screenshots.
Public hosting and live external AI are not verified until a deployment URL and an operator-configured key are tested.

### Deployment verification
The CI container job builds and launches the production image as a non-root user. Run `python3 scripts/verify_deployment.py https://YOUR-PUBLIC-HOST` to verify the public service anonymously. Add `--live-ai` only after the backend key is securely configured; it sends synthetic test data and fails if the service falls back instead of returning a live AI-assisted response. Do not submit until the public URL is confirmed working and tested in an incognito browser.

## Competitive review upgrades
AI-assisted mode uses two independently prompted classification passes on the same evidence; only agreed positive labels can become confirmed candidates. Any failed pass uses conservative fallback. Model agreement is not independent human verification. DecisionGate now records priority, impact, status, source excerpts and question for commercial, schedule, acceptance, approval and explicit dependency decisions. Acceptance checks are proposed and source-linked, not falsely represented as client-approved tests. Reviewer edits stay outside confirmed export. The approach is bounded to the existing stateless service and free-tier Groq account.

### Product interface
The original BriefReady visual system uses light warm-stone surfaces, restrained plum accents, consistent typography and a work-focused review layout. The workspace groups source material, evidence inspection, summary navigation, decision priorities and editable findings. Desktop uses an internal review rail, tablet/mobile use wrapping navigation, and summary buttons select the corresponding real review section. No copied reference layout or external visual assets. Automated layout checks cover 360, 390, 768, 1024 and 1440px; manual visual and accessibility verification remain required.

### Backend reliability
The API accepts at most 200 sentence/line excerpts and uses stable sanitized error codes for invalid JSON, invalid input and excessive segmentation. Each external AI response is limited to 200,000 bytes with a complete nine-second deadline per inference pass; incomplete requests are cancelled. Fallback logs contain only generic categories or HTTP status, never request content, credentials or provider response text.

Frontend dependency resolutions are committed in `frontend/package-lock.json`; CI and Docker use `npm ci` to enforce reproducible dependency installation. The lock was generated by successful CI and its Git blob hash independently checked against the downloaded artifact.

### Public endpoint protection
Default instance-wide review limit: 240 requests/minute and at most 16 simultaneous request handlers, alongside the existing remote-address limit. Browser cross-site and same-site cross-origin POSTs are rejected; direct clients without Fetch Metadata remain supported. External AI reserves a shared budget of 6 two-pass reviews/minute and 120 reviews/day; overflow uses the existing rule-based fallback rather than attempting more provider calls. Both limits are configurable through the documented environment variables. Counters are instance-local and reset on restart, not a distributed or durable provider quota guarantee. Forwarded-header trust remains disabled unless the ingress contract has been independently validated. HSTS and same-origin resource policy supplement the existing CSP and no-store responses.

### Security remediation
The dependency audit prompted migration to the supported Spring Boot 4.1.3 release and Vite 7.3.8. Jackson 2 compatibility is retained for existing API contracts while patching to 2.22.3. CI and container scanning must pass before deployment. No known vulnerability is silently ignored.

### Labeled evaluation
`evaluation/cases.json` contains 110 synthetic, manually labeled client-request regression scenarios; `evaluation/challenge-cases.json` contains another 40. `python3 scripts/evaluate_briefs.py http://127.0.0.1:8080` measures exact requirement and deliverable classification, decision/conflict behavior, clarification, UTF-16 evidence offsets and latency. CI runs this against the actual production image with no provider key. `--live-ai` exercises six representative synthetic cases against a configured HTTPS deployment at a quota-aware cadence. Results distinguish accepted AI responses from deterministic fallback. These are development regression cases, not an independent or statistically representative test of all client requests. No customer data is used.

### Bounded AI recovery
A review has a shared 22-second provider deadline and at most one extra provider call across its two required classification passes. Invalid structured responses and transient server/transport failures may be retried once only when time and instance quota permit. HTTP 429, authorization and other permanent response failures are not immediately retried. Retry reservations count against the shared review budget. Both valid passes remain mandatory; otherwise the result is explicitly rule-based. Sanitized INFO diagnostics include only phase, exception class and HTTP status, never request excerpts, response bodies or credentials. Public acceptance checks the new review-policy identifier before testing all six synthetic cases, with 15-second spacing and no evaluator-level retry or fallback acceptance.

### Reviewer-controlled resolutions and acceptance evidence
A deterministic conflict group may be retired only through complete, explicit reviewer choices backed by an exact client restatement of the retained original wording. All original excerpts, including superseded text, remain visible and exportable. Incomplete overlapping, AI-only, stale or unsupported choices fail closed. The user may also associate a confirmed deliverable with a confirmed explicit acceptance criterion; the association is human-linked, not a verified completion or approval. Editing source text invalidates affected selections; append-safe validated ambiguity links can be rechecked. General ambiguity links require conservative server-side relevance validation, not automatic semantic proof. No account, persistent audit database or external paid service is introduced.

### Resource and performance budgets
The single-instance server bounds Tomcat threads and connections and retains the existing 16-review admission limit, 2-provider-slot limit and AI quota. Static assets are compressed and fingerprinted assets are immutable-cacheable; the application shell must revalidate, and API responses remain no-store and uncompressed. Request excerpts are parsed once per controller call. `scripts/benchmark_local.py` runs only against loopback in a dedicated 512 MiB/one-CPU container, with external AI disabled: 10 sequential and 32 parallel reviews (8 workers), a large 151-excerpt request, cross-request isolation, static transfer budget of 150 kB, p95 local review budget of 1 second and health/memory observations. These are bounded acceptance checks, not a production load capacity or SLA claim. Render cold starts and upstream AI latency remain external dependencies.

CI reuses the verified production image for the isolated resource-constrained benchmark, avoiding an independent Maven download and ensuring the same image is tested. The first container is removed before the benchmark starts; the benchmark has its own fresh memory and CPU limits. Security scanning remains a separate fail-closed workflow.

### Accessibility and browser verification
The review workspace provides keyboard-accessible skip links, main-landmark focus on route changes, focus restoration after evidence inspection, descriptive input limits, visible focus, larger checkbox targets, reduced-motion support and a 320px reflow check. CI retains the Chromium end-to-end suite and adds Chromium, Firefox and WebKit workflow smoke tests with pinned test-only axe-core automated WCAG A/AA checks (2.0, 2.1 and 2.2 tags). Browser tests intentionally allow test-script injection of axe in an isolated local context; the separate production-header and browser regression tests retain normal CSP. Automated audits and keyboard checks do not establish full WCAG conformance or substitute for assistive-technology user testing.

### Final release verification
After the tested revision is deployed, the public workflow waits for the new resolution API contract, verifies anonymous HTTPS health, the static asset cache policy, security headers, client-selected conflict resolution, evidence-linked acceptance criteria and fail-closed invalid/cross-site requests. It then runs the unchanged six-case live Groq evaluation. Only synthetic data is sent. The release acceptance report and live evaluation report are uploaded as workflow artifacts. Render's deployed revision must be checked separately; passing the API contract is not a cryptographic build identity check.

### Independent semantic review
Both Groq passes now receive the same original source excerpts without seeing each other's labels. The shared rubric distinguishes explicit scope from missing commercial or implementation decisions, handles Unicode and language requirements without treating them as ambiguity, and distinguishes complementary features from incompatible constraints. Positive classifications still require agreement of both validated passes; potential conflicts from either pass remain visible. The provider call and timeout budget is unchanged. The public verifier requires the updated review-policy identifier before evaluating the unchanged six live cases. No model accuracy guarantee is implied.

### Requirement intelligence refinement
The shared lexical gate distinguishes concrete runtime-event business rules from optional budget/approval scope, permits explicit changes to existing systems while retaining historical/context exclusions, recognizes narrowly qualified performance and security wording, and separates independent semicolon-delimited imperatives with exact source offsets. The AI rubric is consistent with these conservative gates. Twenty-three additional synthetic regression cases cover positive and negative examples, including Unicode and language-feature requirements. The original 50 cases are retained unchanged. This is not a general natural-language parser: mixed clauses, arbitrary conditional syntax, historical legacy modification requests and multilingual free-text fallback remain conservative and require reviewer interpretation. No production model or infrastructure change is needed.

The expanded labeled suite uses a dedicated loopback-only CI container with a 200-request per-address test allowance and external AI disabled. Default-limit smoke checks, resource-constrained benchmarks, rate-limiter unit tests and the public deployment configuration are unchanged. The evaluator still requires all labeled cases and exact evidence checks to pass; no case is skipped on HTTP 429.

### Context-aware client questions
Client prompts are regenerated from the current unresolved findings after resolution. Conflicts and invalid resolution choices come first, then critical commercial decisions, then contextual security, performance, capacity, scope, design and feature questions. Exact source excerpts remain visible in the question text. Identical normalized prompts are deduplicated, standalone decision questions are consolidated with their ledger entries, and recorded decisions and resolved ambiguity prompts are omitted. Fourteen additional labeled scenarios verify question content, priority and removal; seven new Java tests cover the same workflow. This is deterministic question templating, not open-ended semantic understanding; related but differently worded excerpts can still yield distinct prompts. No extra provider call, frontend contract change or infrastructure is required.

The Docker Maven build permits at most two additional attempts only when a dependency transfer fails with HTTP 429. Compilation and test failures terminate immediately. All attempts run the full Maven package lifecycle, with the same pinned dependency versions; production and CI use the same Dockerfile.

### Clarification relevance refinement
Selecting a confirmed client answer no longer retires an ambiguity by itself. A conservative relevance validator checks the original feature and recognized design, performance, security, capacity, budget and schedule dimensions; partial or unrelated answers, unknown scope, invalid offsets and conflicting excerpts remain open with explicit resolution issues. Positive answers and source offsets remain visible. The client retains already-validated ambiguity links only for newline-separated appends to unchanged source, then the server revalidates all retained links; earlier source edits invalidate them. The old test that accepted a contact form as a resolution for 'Make it modern' is intentionally corrected to a concrete layout answer; rejection of that old behavior is now independently tested. Thirteen new labeled cases and seven new unit tests cover this conservative workflow. It does not claim general semantic equivalence or authenticated client approval, and currently requires one answer to cover all recognized dimensions; arbitrary scope alternatives remain manual.

Clarification regression correction: append-safe links are reconstructed from the last server-validated draft instead of mutable intermediate textarea state. An edit to prior source still invalidates the link, and every restored link must pass server relevance and conflict checks. The browser regression explicitly simulates clearing then pasting an exact append and asserts the returned resolution count. Two new evaluation labels for the identical response-time constraint were corrected to match the existing distinction between a confirmed non-functional constraint and a standalone deliverable (the original partial-answer and wrong-feature rejection assertions remain unchanged).

The append boundary check compares the actual LF/CR character code (10/13), avoiding escape ambiguity. The browser test verifies both the outgoing resolution offsets and the returned validated resolution.

### Advanced scope conflict detection
Explicit count intervals and same-operation duration intervals are compared without unit rounding (milliseconds/seconds/minutes). A complete internal contradiction graph is used for validation, with bounded witnesses published to the UI. An overlapping component may be retired only when each competing original statement is explicitly selected, the retained statement is restated verbatim by the client, and every involved edge is deterministically supported; incomplete or conflicting selections retire nothing. The interface lists candidate superseded statements in the confirmation dialog; server validation remains authoritative. This is conservative lexical comparison, not general semantic equivalence, automatic currency conversion or client authentication.

### Local document exports
The Download format selector supports plain text and editable Rich Text Format (.rtf, compatible with Word and other editors). Print / PDF uses the native browser print dialog; select Save as PDF where available. Both use the same complete brief with original quotes, decision status, unresolved questions, reviewer edits, and checklist. User-controlled RTF characters and UTF-16 units are encoded as text; neither format uploads the brief or needs external storage. Exports are disabled when source text is stale or review is running. Browser verification checks the editable download and generates an actual PDF from the print view. The interface remains session-only; browser reload clears the workspace.

### Public API security refinement
Only the exact canonical POST /api/v1/briefs route is accepted. Alternate encoded, matrix-parameter and duplicate-slash POST paths are denied before routing. JSON must be UTF-8; compressed bodies, invalid UTF-8, duplicate members, fractional offsets and absent/null source offsets are rejected. This prevents implicit zero-offset selection and conflicting AI-consent fields. Provider JSON is also parsed with duplicate detection and trailing-token rejection. Rate-limit windows cannot be replenished by clock rollback, and the concurrency permit is released on downstream exceptions. No database, secrets in source, new dependencies, or relaxed limits were introduced. Automated tests and vulnerability scans are not a penetration-test certification.

### Reliability hardening
Provider failures enter a 30-second instance-local monotonic cooldown, then allow one recovery probe. The existing deadline, retry, semaphore and quota remain authoritative; no review data is cached. A synchronous browser submission guard prevents duplicate POST requests before React updates the disabled state. In CI, a separate 512 MiB / one CPU container runs 120 synthetic reviews in ten waves (eight workers, two seconds between waves), half with AI consent but no provider key, half local-only. It validates unique source isolation, explicit fallback labeling, p95/max latency and post-load health. The request allowance is changed only for this isolated test. This does not establish production capacity, live provider availability, or cold-start latency on Render.

### Expanded quality gates
The existing 110 labeled regression cases remain unchanged. A separately authored 40-case synthetic challenge suite covers new domains, hostile and contextual text, Unicode/line endings, numeric comparisons, decision validation and review interactions. CI evaluates both suites separately; each must pass exact expected confirmed requirements and deliverables plus evidence integrity and scenario assertions. Cross-field invariants reject conflicting confirmed evidence, unsupported deliverables, inconsistent acceptance counts, active superseded statements and an incorrectly opened readiness gate. The challenge suite is a transparent authored validation set, not a statistically representative or blind independent benchmark. No real client data or provider calls are used by these CI evaluations.

### Round 2 release gate
The final public verification requires releaseContract `m11-final-20261208-v1` in addition to the two-pass review-policy identifier. The anonymous HTTPS test adds normalized duration conflict, irrelevant clarification and duplicate-consent rejection checks. Render commit identity is checked separately from the behavioral marker. The latest completed QA baseline (26c8f45) passed 109 backend tests, 150/150 synthetic cases (110 regression + 40 challenge), zero evidence integrity errors, 30 automated accessibility states across three browser engines, 120/120 sustained local requests (p95 492.37 ms at 512 MiB / one CPU), and configured high/critical dependency and image/secret checks. These are measured baseline results, not claims of universal accuracy, penetration-test certification or production SLA. The final release revision must pass CI and live AI verification before submission.
