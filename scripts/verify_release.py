"""Anonymous release acceptance against the public HTTPS deployment.
Uses a handful of synthetic, non-confidential reviews; no load test or provider key.
"""
import argparse
import json
import urllib.error
import urllib.request
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import urlsplit
from verify_deployment import call

class Assets(HTMLParser):
    def __init__(self):
        super().__init__()
        self.paths=[]
    def handle_starttag(self,tag,attrs):
        a=dict(attrs)
        path=a.get("src") if tag=="script" else a.get("href") if tag=="link" and a.get("rel")=="stylesheet" else None
        if path and path.startswith("/assets/") and not path.startswith("//"):
            self.paths.append(path)

def evidence(item,source,clarification):
    assert item["source"] in ("REQUEST","CLARIFICATION")
    original=source if item["source"]=="REQUEST" else clarification
    start,end=item["start"],item["end"]
    encoded=original.encode("utf-16-le")
    assert 0<=start<end<=len(encoded)//2
    assert encoded[start*2:end*2].decode("utf-16-le")==item["quote"]

def main():
    p=argparse.ArgumentParser()
    p.add_argument("url")
    p.add_argument("--output",default="public-release-results.json")
    args=p.parse_args()
    base=args.url.rstrip("/")
    u=urlsplit(base)
    assert u.scheme=="https" and u.hostname and not u.username and not u.query and not u.fragment
    checks=[]
    def passed(name):
        checks.append(name)
        print("PASS: "+name,flush=True)
    health=json.loads(call(base,"/api/v1/health")[0])
    assert health["status"]=="ok" and health["aiConfigured"] is True
    assert health["reviewPolicy"]=="two-pass-independent-v2"
    assert health.get("releaseContract")=="m11-final-20261208-v1"
    passed("Anonymous health, configured AI and final release contract")
    html,headers=call(base,"/")
    assert "no-cache" in headers.get("Cache-Control","")
    assert headers.get("Strict-Transport-Security")=="max-age=31536000"
    assert headers.get("X-Frame-Options")=="DENY"
    assert headers.get("X-Content-Type-Options")=="nosniff"
    assert headers.get("Referrer-Policy")=="no-referrer"
    assert headers.get("Cross-Origin-Resource-Policy")=="same-origin"
    assert "frame-ancestors 'none'" in headers.get("Content-Security-Policy","")
    passed("Public shell and security headers")
    assets=Assets();assets.feed(html.decode())
    assert assets.paths
    for asset in assets.paths:
        req=urllib.request.Request(base+asset,headers={"Accept-Encoding":"gzip"})
        with urllib.request.urlopen(req,timeout=30) as response:
            assert response.status==200
            assert "immutable" in response.headers.get("Cache-Control","")
            assert response.read()
    passed("Public fingerprinted static assets")
    yes="The app must include login."
    no="The app must not include login."
    source=yes+" "+no
    clarification=yes+"\nAcceptance criteria: login test passes"
    payload={"request":source,"clarification":clarification,"allowExternalAi":False,
             "conflictChoices":[{"keptStart":0,"supersededStart":len(yes)+1,"clarificationStart":0}],
             "criterionLinks":[{"deliverableSource":"REQUEST","deliverableStart":0,
                               "criterionSource":"CLARIFICATION","criterionStart":len(yes)+1}]}
    raw,headers=call(base,"/api/v1/briefs",payload)
    draft=json.loads(raw)
    assert "no-store" in headers.get("Cache-Control","") and not headers.get("Content-Encoding")
    assert draft["mode"]=="RULE_BASED_DRAFT" and draft["originalRequest"]==source and draft["clarification"]==clarification
    assert not draft["conflicts"] and not draft["resolutionIssues"]
    assert draft["deliverables"]==[yes]
    resolved=draft["resolvedConflicts"]
    assert len(resolved)==1 and resolved[0]["kept"]["quote"]==yes and resolved[0]["superseded"]["quote"]==no and resolved[0]["answer"]["quote"]==yes
    for k in ("kept","superseded","answer"):
        evidence(resolved[0][k],source,clarification)
    passed("Conflict resolution and preserved original evidence")
    criterion=draft["acceptanceChecks"][0]
    assert criterion["status"]=="CLIENT_CRITERION_LINKED"
    assert criterion["linkedCriterion"]["quote"]=="Acceptance criteria: login test passes"
    evidence(criterion["linkedCriterion"],source,clarification)
    evidence(criterion["deliverable"],source,clarification)
    passed("Client-linked acceptance criterion and no-store review")
    invalid={**payload,"clarification":"Build a dashboard.","criterionLinks":[]}
    rejected=json.loads(call(base,"/api/v1/briefs",invalid)[0])
    assert rejected["conflicts"] and rejected["resolutionIssues"] and not rejected["resolvedConflicts"]
    assert rejected["decisionGate"]["status"]=="NEEDS_CLARIFICATION"
    passed("Invalid conflict resolution fails closed")
    req=urllib.request.Request(base+"/api/v1/briefs",data=json.dumps({"request":yes}).encode(),
        headers={"Content-Type":"application/json","Sec-Fetch-Site":"cross-site"})
    try:
        with urllib.request.urlopen(req,timeout=30):
            raise AssertionError("Cross-site request was accepted")
    except urllib.error.HTTPError as err:
        assert err.code==403
    passed("Cross-site review rejection")
    source="The API must respond within 200 ms. The API must respond in at least 1 second."
    draft=json.loads(call(base,"/api/v1/briefs",{"request":source,"allowExternalAi":False})[0])
    assert draft["conflicts"] and not draft["confirmedRequirements"]
    passed("Normalized duration contradiction remains blocked")
    draft=json.loads(call(base,"/api/v1/briefs",{"request":"Make the dashboard modern.","clarification":"Build a contact form.","allowExternalAi":False,"resolutions":[{"requestStart":0,"clarificationStart":0}]})[0])
    assert draft["resolutionIssues"] and not draft["resolvedAmbiguities"]
    passed("Unrelated clarification cannot retire ambiguity")
    req=urllib.request.Request(base+"/api/v1/briefs",data=b'{"request":"Build a report.","allowExternalAi":false,"allowExternalAi":true}',headers={"Content-Type":"application/json"})
    try:
        with urllib.request.urlopen(req,timeout=30):
            raise AssertionError("Duplicate consent field was accepted")
    except urllib.error.HTTPError as err:
        assert err.code==400
    passed("Ambiguous JSON consent rejected")
    report={"url":base,"releaseContract":health["releaseContract"],"passed":len(checks),"checks":checks,"scope":"anonymous synthetic release acceptance; no production load testing"}
    Path(args.output).write_text(json.dumps(report,indent=2)+"\n")
    print("FINAL PUBLIC RELEASE ACCEPTANCE PASSED",flush=True)
if __name__=="__main__":
    main()
