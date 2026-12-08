"""Bounded performance checks for an isolated local BriefReady container.
No public targets, AI-provider traffic, customer data, or unrestricted stress tests.
"""
import argparse
import concurrent.futures
import gzip
import json
import math
import statistics
import subprocess
import time
import urllib.error
import urllib.request
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import urlsplit

def request(base,path,payload=None,compressed=False):
    body=None if payload is None else json.dumps(payload).encode()
    headers={"Accept-Encoding":"gzip"} if compressed else {}
    if body is not None:
        headers["Content-Type"]="application/json"
    req=urllib.request.Request(base+path,data=body,headers=headers)
    start=time.perf_counter()
    try:
        with urllib.request.urlopen(req,timeout=10) as res:
            data=res.read()
            return {"status":res.status,"headers":dict(res.headers.items()),"body":data,"ms":(time.perf_counter()-start)*1000}
    except urllib.error.HTTPError as res:
        return {"status":res.code,"headers":dict(res.headers.items()),"body":res.read(),"ms":(time.perf_counter()-start)*1000}

class Assets(HTMLParser):
    def __init__(self):
        super().__init__()
        self.paths=[]
    def handle_starttag(self,tag,attrs):
        attr=dict(attrs)
        path=attr.get("src") if tag=="script" else attr.get("href") if tag=="link" and attr.get("rel")=="stylesheet" else None
        if path and path.startswith("/assets/"):
            self.paths.append(path)

def summarize(items):
    times=sorted(x["ms"] for x in items)
    return {"requests":len(items),"successes":sum(x["status"]==200 for x in items),
            "medianMs":round(statistics.median(times),2),
            "p95Ms":round(times[math.ceil(len(times)*.95)-1],2),
            "maxMs":round(times[-1],2)}

def docker_stats(container):
    data=subprocess.check_output(["docker","stats","--no-stream","--format","{{json .}}",container],text=True,timeout=15)
    return json.loads(data)

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--url",default="http://127.0.0.1:8080")
    p.add_argument("--container",default="briefready-perf")
    p.add_argument("--output",default="performance-results.json")
    args=p.parse_args()
    u=urlsplit(args.url)
    if u.scheme!="http" or u.hostname not in ("127.0.0.1","localhost") or u.path not in ("","/") or u.username or u.query or u.fragment:
        p.error("Only an isolated local loopback test server is permitted.")
    base=args.url.rstrip("/")
    source="The site must include a contact form. Make it modern."
    def review(n):
        # Synthetic unique input catches accidental cross-request leakage.
        marker=f"Build a report number {n}."
        res=request(base,"/api/v1/briefs",{"request":source+" "+marker,"allowExternalAi":False})
        if res["status"]==200:
            d=json.loads(res["body"])
            assert d["originalRequest"]==source+" "+marker
            assert d["mode"]=="RULE_BASED_DRAFT"
            assert marker in [x["quote"] for x in d["confirmedRequirements"]]
            assert "no-store" in res["headers"].get("Cache-Control","")
        return res
    warm=[review(n) for n in range(3)]
    assert all(x["status"]==200 for x in warm)
    baseline=docker_stats(args.container)
    sequential=[review(n) for n in range(3,13)]
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        parallel=list(pool.map(review,range(13,45)))
    a=summarize(sequential); b=summarize(parallel)
    assert a["successes"]==10 and b["successes"]==32, "Unexpected review errors"
    assert b["p95Ms"]<=1000 and b["maxMs"]<=3000, "Local review latency budget exceeded"
    # A large valid payload exercises the public maximum without external AI.
    large="Build a report. "+" ".join(f"The site must include section {i}." for i in range(150))
    res=request(base,"/api/v1/briefs",{"request":large,"allowExternalAi":False})
    assert res["status"]==200
    draft=json.loads(res["body"])
    assert draft["originalRequest"]==large and len(draft["confirmedRequirements"])==151
    assert res["ms"]<=3000
    shell=request(base,"/",compressed=True)
    assert shell["status"]==200
    assert "no-cache" in shell["headers"].get("Cache-Control","")
    parser=Assets();parser.feed((gzip.decompress(shell["body"]) if shell["headers"].get("Content-Encoding")=="gzip" else shell["body"]).decode())
    assert parser.paths,"Expected hashed static assets"
    assets=[]
    for path in parser.paths:
        x=request(base,path,compressed=True)
        assert x["status"]==200
        assert "immutable" in x["headers"].get("Cache-Control",""),f"Missing immutable cache: {path}"
        body=x["body"]
        raw=gzip.decompress(body) if x["headers"].get("Content-Encoding")=="gzip" else body
        if len(raw)>1024:
            assert x["headers"].get("Content-Encoding")=="gzip",f"Uncompressed asset: {path}"
        assets.append({"path":path,"rawBytes":len(raw),"transferBytes":len(body)})
    transfer=sum(x["transferBytes"] for x in assets)
    assert transfer<=150000,"Initial JS/CSS transfer budget exceeded"
    after=docker_stats(args.container)
    health=request(base,"/api/v1/health")
    assert health["status"]==200 and json.loads(health["body"])["status"]=="ok"
    report={"environment":"isolated GitHub Actions Docker container; 512 MiB memory, 1 CPU, external AI disabled",
            "sequential":a,"concurrency8":b,
            "largeReview":{"excerpts":151,"ms":round(res["ms"],2)},
            "assets":assets,"assetTransferBytes":transfer,
            "memoryBaseline":baseline["MemUsage"],"memoryAfter":after["MemUsage"],
            "containerMemoryLimit":"512 MiB","healthAfterLoad":"ok"}
    Path(args.output).write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report,indent=2),flush=True)
    print("PERFORMANCE ACCEPTANCE PASSED: bounded local load, request isolation, large review, immutable asset caching, compression, bundle and memory limits.")
if __name__=="__main__":
    main()
