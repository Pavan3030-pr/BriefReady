"""Read-only health and synthetic review checks for a deployed BriefReady instance."""
import argparse
import json
import urllib.request
from urllib.parse import urlparse

def call(base, path, payload=None):
    body = None if payload is None else json.dumps(payload).encode()
    req = urllib.request.Request(base + path, data=body, headers={"Content-Type": "application/json", "Accept": "application/json" if payload is not None or path.startswith("/api/") else "text/html"})
    with urllib.request.urlopen(req, timeout=40) as response:
        return response.read(), response.headers

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("url")
    parser.add_argument("--live-ai", action="store_true", help="Require an actual AI-assisted response; sends synthetic text only")
    args = parser.parse_args()
    base = args.url.rstrip("/")
    parsed = urlparse(base)
    if parsed.scheme != "https" and not (parsed.scheme == "http" and parsed.hostname in ("localhost", "127.0.0.1")):
        parser.error("Use HTTPS for public deployments.")
    html, headers = call(base, "/")
    assert b"BriefReady" in html, "Landing page not served"
    assert headers.get("X-Frame-Options") == "DENY", "Security header missing"
    health = json.loads(call(base, "/api/v1/health")[0])
    assert health["status"] == "ok", health
    source = "The portal must include a contact form. Make it modern. The portal must include login. The portal must not include login."
    raw, headers = call(base, "/api/v1/briefs", {"request": source, "allowExternalAi": False})
    draft = json.loads(raw)
    assert draft["originalRequest"] == source
    assert draft["mode"] == "RULE_BASED_DRAFT"
    assert any(i["quote"] == "The portal must include a contact form." for i in draft["confirmedRequirements"])
    assert any(i["quote"] == "Make it modern." for i in draft["ambiguities"])
    assert draft["conflicts"] and draft["missingDecisions"] and draft["clientQuestions"]
    assert draft["deliverables"]
    assert "no-store" in headers.get("Cache-Control", "")
    for item in draft["confirmedRequirements"] + draft["ambiguities"] + draft["deliverableEvidence"]:
        assert item["quote"] in source
    print("PASS: landing, health, security headers, no-key fallback, evidence, conflicts, decisions and deliverables.")
    numeric = json.loads(call(base, "/api/v1/briefs", {"request": "The site must have five pages. The site must have three pages.", "allowExternalAi": False})[0])
    assert numeric["conflicts"] and not numeric["confirmedRequirements"], "Exact numeric conflict not blocked"
    print("PASS: exact numeric conflict blocked.")
    # Round 1/2 contract: clarification must be explicit and source-linked.
    answer = "The portal must include a two-column layout."
    clarified = json.loads(call(base, "/api/v1/briefs", {
        "request": "Make it modern.", "clarification": answer,
        "resolutions": [{"requestStart": 0, "clarificationStart": 0}],
        "allowExternalAi": False})[0])
    assert clarified["originalRequest"] == "Make it modern."
    assert clarified["clarification"] == answer
    assert len(clarified["resolvedAmbiguities"]) == 1
    assert clarified["resolvedAmbiguities"][0]["original"]["quote"] == "Make it modern."
    assert clarified["resolvedAmbiguities"][0]["answer"]["quote"] == answer
    assert clarified["deliverables"] == [answer]
    assert clarified["missingDecisions"] and clarified["clientQuestions"]
    assert clarified["decisionGate"]["status"] == "NEEDS_CLARIFICATION"
    print("PASS: explicit clarification, source provenance, confirmed-only scope and unresolved decision gate.")
    complete = json.loads(call(base, "/api/v1/briefs", {
        "request": "Build a contact form.\\nDeadline: 2027-01-15\\nBudget: 5000 INR\\nAcceptance criteria: form submits successfully\\nApprover: Product owner",
        "allowExternalAi": False})[0])
    assert complete["decisionGate"]["status"] == "HUMAN_REVIEW"
    assert complete["deliverables"] == ["Build a contact form."]
    assert not complete["missingDecisions"]
    assert len(complete["acceptanceChecks"]) == 1
    print("PASS: complete scope advances only to human review, not automatic approval.")
    if args.live_ai:
        assert health.get("aiConfigured"), "Backend AI key is not configured"
        data = json.loads(call(base, "/api/v1/briefs", {"request": source, "allowExternalAi": True})[0])
        assert data["mode"] == "AI_ASSISTED", data.get("generationNote", "AI did not return a valid response")
        assert data["originalRequest"] == source
        for item in data["confirmedRequirements"] + data["ambiguities"] + data["deliverableEvidence"]:
            assert item["quote"] in source
        print("PASS: live AI response and source provenance.")

if __name__ == "__main__":
    main()
