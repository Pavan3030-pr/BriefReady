# BriefReady
Source-grounded client brief review — Team TechGaint, CodeElitePune Round 2.

## M1
Java 21 / Spring Boot, React / TypeScript, versioned REST API, conservative rule-based draft, and CI. No database, login, API keys or external service required. M1 is not the final AI or UX implementation.

## Local development
Requires Java 21, Maven 3.9+, Node 22.12+ and npm.

Terminal 1: `cd backend && mvn spring-boot:run`

Terminal 2: `cd frontend && npm install && npm run dev`

Open http://localhost:5173. Vite proxies /api to 8080.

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
GET /api/v1/health
POST /api/v1/briefs with {"request":"Client request text"} (nonblank, max 12000 chars). Response: originalRequest, confirmedRequirements, ambiguities, missingDecisions, deliverables, clientQuestions, mode. Evidence uses literal excerpts. HTTP 400 for invalid requests. Drafts require human review. Rule-based mode intentionally does not infer deliverables. No request persistence; avoid confidential material in public demos.

## Next
AI generation, evidence validation, conflict detection, decision gates, clarification flow, full Linear/Dovetail-inspired UI, live tests and deployment. No production readiness claim yet.
