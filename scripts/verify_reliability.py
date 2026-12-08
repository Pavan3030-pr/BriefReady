"""Bounded sustained-load and fallback reliability check, isolated local container only."""
import argparse
import concurrent.futures
import json
import time
from pathlib import Path
from urllib.parse import urlsplit
from benchmark_local import request,summarize,docker_stats

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--url",default="http://127.0.0.1:8080")
    p.add_argument("--container",default="briefready-reliability")
    p.add_argument("--output",default="reliability-results.json")
    args=p.parse_args()
    u=urlsplit(args.url)
    if u.scheme!="http" or u.hostname not in ("127.0.0.1","localhost") or u.path not in ("","/") or u.username or u.password or u.query or u.fragment:
        p.error("Only an isolated loopback server is permitted.")
    base=args.url.rstrip("/")
    health=request(base,"/api/v1/health")
    assert health["status"]==200 and json.loads(health["body"])["aiConfigured"] is False,"No provider key may be configured"
    def review(n):
        text=f"Build a report for test batch {n}. Make it modern."
        opted_in=n%2==0
        result=request(base,"/api/v1/briefs",{"request":text,"allowExternalAi":opted_in})
        assert result["status"]==200,(n,result["status"])
        draft=json.loads(result["body"])
        assert draft["originalRequest"]==text and draft["mode"]=="RULE_BASED_DRAFT"
        assert [x["quote"] for x in draft["confirmedRequirements"]]==[f"Build a report for test batch {n}."]
        assert "no-store" in result["headers"].get("Cache-Control","")
        assert ("AI unavailable" in draft["generationNote"]) if opted_in else ("no external AI request" in draft["generationNote"])
        return result
    before=docker_stats(args.container)
    started=time.monotonic()
    waves=[]
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        for i in range(10):
            wave=list(pool.map(review,range(i*12,(i+1)*12)))
            waves.extend(wave)
            if i<9:time.sleep(2)
    metrics=summarize(waves)
    assert metrics["successes"]==120 and metrics["p95Ms"]<=1000 and metrics["maxMs"]<=3000
    health=request(base,"/api/v1/health")
    assert health["status"]==200
    after=docker_stats(args.container)
    report={"environment":"isolated 512 MiB / 1 CPU; no provider key; test-only request allowance",
            "durationSeconds":round(time.monotonic()-started,2),"waves":10,"concurrency":8,
            "optedInFallbackRequests":60,"localOnlyRequests":60,"latency":metrics,
            "memoryBefore":before["MemUsage"],"memoryAfter":after["MemUsage"],"healthAfterLoad":"ok"}
    Path(args.output).write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report,indent=2),flush=True)
    print("RELIABILITY ACCEPTANCE PASSED: sustained mixed opt-in/local fallback, source isolation and health recovery.")
if __name__=="__main__":main()
