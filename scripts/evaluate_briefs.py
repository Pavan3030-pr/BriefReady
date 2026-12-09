"""Synthetic, explicitly labeled review scenarios. No real client data or credentials."""
import argparse
import json
import statistics
import time
from pathlib import Path
from urllib.parse import urlparse
from verify_deployment import call

ROOT = Path(__file__).resolve().parents[1]

def utf16_slice(s, start, end):
    return s.encode("utf-16-le")[start*2:end*2].decode("utf-16-le")

def compare(expected, actual):
    return len(expected & actual), len(actual - expected), len(expected - actual)

def ratio(a,b):
    return round(a / b, 4) if b else 1.0

def evaluate(base, cases, ai=False):
    totals = {"requirements": [0,0,0], "deliverables": [0,0,0]}
    outcomes, latencies = [], []
    integrity_errors = 0
    fallback_count = 0
    critical = {name: [0,0] for name in ("ambiguities","conflicts","decisions")}
    for case in cases:
        payload = {"request": case["source"], "clarification": case.get("clarification",""),
                   "resolutions":case.get("resolutions",[]),
                   "conflictChoices":case.get("conflictChoices",[]),
                   "criterionLinks":case.get("criterionLinks",[]), "allowExternalAi": ai}
        started = time.monotonic()
        draft = json.loads(call(base, "/api/v1/briefs", payload)[0])
        duration = round((time.monotonic()-started)*1000,2)
        latencies.append(duration)
        errors = []
        if ai and draft["mode"] != "AI_ASSISTED":
            fallback_count += 1
            errors.append("AI did not return an accepted two-pass response")
        if not ai and draft["mode"] != "RULE_BASED_DRAFT":
            errors.append("External AI unexpectedly used")
        if draft["originalRequest"] != payload["request"] or draft["clarification"] != payload["clarification"]:
            errors.append("Source text changed")
            integrity_errors += 1
        required = {x["quote"] for x in draft["confirmedRequirements"]}
        delivered = set(draft["deliverables"])
        for name, expected, actual in [("requirements",set(case["confirmed"]),required),("deliverables",set(case["deliverables"]),delivered)]:
            scores = compare(expected,actual)
            totals[name] = [a+b for a,b in zip(totals[name],scores)]
            if expected != actual:
                errors.append(f"{name}: extra={sorted(actual-expected)} missing={sorted(expected-actual)}")
        evidence = draft["confirmedRequirements"] + draft["ambiguities"] + draft["deliverableEvidence"]
        evidence += [item for c in draft["conflicts"] for item in (c["first"],c["second"])]
        evidence += [item for c in draft["resolvedAmbiguities"] for item in (c["original"],c["answer"])]
        evidence += [item for d in draft["decisionLedger"] for item in d["evidence"]]
        evidence += [c["deliverable"] for c in draft["acceptanceChecks"]]
        evidence += [c["linkedCriterion"] for c in draft["acceptanceChecks"] if c.get("linkedCriterion")]
        evidence += [item for c in draft.get("resolvedConflicts",[]) for item in (c["kept"],c["superseded"],c["answer"])]
        for item in evidence:
            original = payload["request"] if item["source"]=="REQUEST" else payload["clarification"]
            try:
                valid = item["source"] in ("REQUEST","CLARIFICATION") and 0 <= item["start"] < item["end"] <= len(original.encode("utf-16-le"))//2 and utf16_slice(original,item["start"],item["end"])==item["quote"]
            except (UnicodeError,TypeError,KeyError):
                valid = False
            if not valid:
                integrity_errors += 1
                errors.append("Invalid evidence offset or quote")
        if not delivered.issubset(required):
            integrity_errors += 1
            errors.append("Deliverable without a confirmed source")
        # Cross-field invariants are independent of the scenario's expected labels.
        def identity(item):
            return (item["source"],item["start"],item["end"])
        confirmed_ids={identity(i) for i in draft["confirmedRequirements"]}
        ambiguous_ids={identity(i) for i in draft["ambiguities"]}
        conflict_ids={identity(i) for c in draft["conflicts"] for i in (c["first"],c["second"])}
        if any(i["text"] != i["quote"] for i in draft["confirmedRequirements"]):
            integrity_errors += 1
            errors.append("Confirmed claim text differs from source")
        if [i["quote"] for i in draft["deliverableEvidence"]] != draft["deliverables"]:
            integrity_errors += 1
            errors.append("Deliverable list differs from source evidence")
        if confirmed_ids & ambiguous_ids or confirmed_ids & conflict_ids:
            integrity_errors += 1
            errors.append("Conflicting or ambiguous evidence also marked confirmed")
        if any(identity(i) not in confirmed_ids for i in draft["deliverableEvidence"]):
            integrity_errors += 1
            errors.append("Deliverable evidence not in confirmed source set")
        if len(draft["acceptanceChecks"]) != len(draft["deliverables"]):
            errors.append("Acceptance checklist is not aligned with deliverables")
        for r in draft["resolvedConflicts"]:
            if identity(r["superseded"]) in confirmed_ids or identity(r["superseded"]) in conflict_ids:
                errors.append("Superseded statement remains active")
        if "linkedCriteria" in case and sum(x.get("linkedCriterion") is not None for x in draft["acceptanceChecks"]) != case["linkedCriteria"]:
            errors.append("Unexpected linked acceptance count")
        if draft["decisionGate"]["status"]=="HUMAN_REVIEW" and (draft["ambiguities"] or draft["conflicts"] or draft["missingDecisions"] or draft["resolutionIssues"] or not required):
            errors.append("Readiness gate opened with unresolved evidence")
        if len(draft["conflicts"]) < case.get("minConflicts",0):
            errors.append("Expected conflict not detected")
        if len(draft["conflicts"]) > case.get("maxConflicts",1000):
            errors.append("Unexpected conflict")
        decisions={x["id"]:x["status"] for x in draft["decisionLedger"]}
        for key,value in case.get("decision",{}).items():
            if decisions.get(key)!=value:
                errors.append(f"{key} decision expected {value}, got {decisions.get(key)}")
        if "gate" in case and case["gate"]!=draft["decisionGate"]["status"]:
            errors.append("Incorrect readiness gate")
        if case.get("dependency") and not any(x.startswith("dependency-") for x in decisions):
            errors.append("Dependency not flagged")
        if "resolvedConflicts" in case and len(draft["resolvedConflicts"])!=case["resolvedConflicts"]:
            errors.append("Unexpected resolved conflict count")
        if "resolved" in case and len(draft["resolvedAmbiguities"])!=case["resolved"]:
            errors.append("Incorrect clarification resolution count")
        for expected in case.get("resolutionIssueContains",[]):
            if not any(expected.casefold() in issue.casefold() for issue in draft["resolutionIssues"]):
                errors.append(f"Missing clarification validation issue: {expected}")
        if "ambiguities" in case:
            expected_ambiguities=case["ambiguities"]
            actual_ambiguities=[item["quote"] for item in draft["ambiguities"]]
            if actual_ambiguities!=expected_ambiguities:
                errors.append(f"Ambiguity excerpts: expected={expected_ambiguities!r} actual={actual_ambiguities!r}")
        if "ambiguityContains" in case and not any(case["ambiguityContains"]==item["quote"] for item in draft["ambiguities"]):
            errors.append("Original ambiguity was incorrectly dismissed")
        questions=draft["clientQuestions"]
        normalized=[ " ".join(q.casefold().split()) for q in questions ]
        if len(normalized)!=len(set(normalized)):
            errors.append("Duplicate client questions")
        for expected in case.get("questionContains",[]):
            if not any(expected.casefold() in q.casefold() for q in questions):
                errors.append(f"Missing targeted client question: {expected}")
        for forbidden in case.get("questionExcludes",[]):
            if any(forbidden.casefold() in q.casefold() for q in questions):
                errors.append(f"Redundant or resolved client question: {forbidden}")
        if "firstQuestionContains" in case and (not questions or case["firstQuestionContains"].casefold() not in questions[0].casefold()):
            errors.append("Incorrect question priority")
        # Positive labels are explicit; unlabeled issues are not treated as negatives.
        expected_issues=set(case.get("criticalAmbiguities",[]))
        found_issues={x["quote"] for x in draft["ambiguities"]}
        critical["ambiguities"][0]+=len(expected_issues & found_issues)
        critical["ambiguities"][1]+=len(expected_issues)
        if "criticalConflictPairs" in case:
            expected_pairs={tuple(sorted(pair)) for pair in case["criticalConflictPairs"]}
            actual_pairs={tuple(sorted((c["first"]["quote"],c["second"]["quote"]))) for c in draft["conflicts"]}
            critical["conflicts"][0]+=len(expected_pairs & actual_pairs)
            critical["conflicts"][1]+=len(expected_pairs)
            if not expected_pairs <= actual_pairs:
                errors.append(f"Missing exact conflict witnesses: {expected_pairs-actual_pairs!r}")
        elif case.get("minConflicts",0)>0:
            critical["conflicts"][0]+=min(len(draft["conflicts"]),case["minConflicts"])
            critical["conflicts"][1]+=case["minConflicts"]
        for key,status in case.get("decision",{}).items():
            if status in ("OPEN","CONFLICT"):
                critical["decisions"][1]+=1
                critical["decisions"][0]+=int(decisions.get(key)==status)
        outcomes.append({"id":case["id"],"category":case["category"],"mode":draft["mode"],"latencyMs":duration,"errors":errors})
        print(f"{case['id']}: {'PASS' if not errors else 'FAIL'} ({duration:.1f} ms)",flush=True)
        for error in errors:
            print("  "+error,flush=True)
        if ai and case != cases[-1]:
            time.sleep(15)
    metrics={}
    for name,(tp,fp,fn) in totals.items():
        precision,recall=ratio(tp,tp+fp),ratio(tp,tp+fn)
        metrics[name]={"truePositive":tp,"falsePositive":fp,"falseNegative":fn,"precision":precision,"recall":recall,
                       "f1":round(2*precision*recall/(precision+recall),4) if precision+recall else 0}
    critical_report={name:{"detected":hit,"labeled":total,"recall":ratio(hit,total) if total else None} for name,(hit,total) in critical.items()}
    hit=sum(v[0] for v in critical.values()); total=sum(v[1] for v in critical.values())
    critical_report["overall"]={"detected":hit,"labeled":total,"recall":ratio(hit,total) if total else None}
    passed=sum(not x["errors"] for x in outcomes)
    return {"mode":"live-ai" if ai else "fallback","caseCount":len(cases),"passed":passed,
            "failed":len(cases)-passed,"evidenceIntegrityErrors":integrity_errors,"aiFallbackCount":fallback_count,
            "metrics":metrics,"criticalIssueRecall":critical_report,"latencyMs":{"median":round(statistics.median(latencies),2),"max":max(latencies)},
            "cases":outcomes}

def main():
    p=argparse.ArgumentParser()
    p.add_argument("url")
    p.add_argument("--live-ai",action="store_true",help="Evaluate six synthetic cases against configured Groq; no private content")
    p.add_argument("--output",default="evaluation-results.json")
    p.add_argument("--suite",choices=["regression","challenge"],default="regression")
    args=p.parse_args()
    base=args.url.rstrip("/")
    parsed=urlparse(base)
    if parsed.scheme!="https" and not (parsed.scheme=="http" and parsed.hostname in ("localhost","127.0.0.1")):
        p.error("Use HTTPS or local loopback.")
    if args.live_ai and args.suite!="regression":
        p.error("Live AI uses only the bounded regression sample.")
    suite="cases.json" if args.suite=="regression" else "challenge-cases.json"
    cases=json.loads((ROOT/"evaluation"/suite).read_text())
    assert cases and len({c["id"] for c in cases})==len(cases), "Empty or duplicate case identifiers"
    if args.live_ai:
        ids={"agency-01","retail-01","conditional-01","conflict-01","injection-01","unicode-01"}
        cases=[c for c in cases if c["id"] in ids]
    report=evaluate(base,cases,args.live_ai)
    report["suite"]=args.suite
    Path(args.output).write_text(json.dumps(report,indent=2)+"\n")
    summary={k:v for k,v in report.items() if k!="cases"}
    print(json.dumps(summary,indent=2))
    # Exact case acceptance is intentional; passing provenance alone is insufficient.
    if args.suite=="regression" and not args.live_ai:
        for name, result in report["criticalIssueRecall"].items():
            if not result["labeled"] or result["recall"] < 0.9:
                raise SystemExit(f"Critical issue recall gate failed: {name}: {result}")
    if report["failed"] or report["evidenceIntegrityErrors"] or report["aiFallbackCount"]:
        raise SystemExit(1)

if __name__=="__main__":
    main()
