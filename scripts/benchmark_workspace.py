"""Bounded authenticated workload against the disposable CI PostgreSQL application."""
import concurrent.futures
import json
import time
import uuid
import urllib.request
import urllib.error
from pathlib import Path
from benchmark_local import summarize

BASE = "http://127.0.0.1:8080/api/v1"
PASSWORD = "synthetic-workspace-password-123"

def call(path, method="GET", data=None, token=None, expected=200):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE+path, data=None if data is None else json.dumps(data).encode(), headers=headers, method=method)
    start = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=15) as response:
            status, body = response.status, response.read()
    except urllib.error.HTTPError as response:
        status, body = response.code, response.read()
    elapsed = (time.perf_counter()-start)*1000
    assert status == expected, (path, status, expected)
    return (json.loads(body) if body and status < 300 else None), {"status": 200, "ms": elapsed}

def main():
    tokens, projects, metrics = [], [], []
    try:
        for i in range(4):
            email = str(uuid.uuid4())+"@example.test"
            call("/accounts/register", "POST", {"email":email,"password":PASSWORD}, expected=204)
            session,_ = call("/accounts/login","POST",{"email":email,"password":PASSWORD})
            token = session["token"]
            tokens.append(token)
            source = "Synthetic private project "+str(uuid.uuid4())
            project,_ = call("/projects","POST",{"name":"Performance fixture","request":source},token,201)
            projects.append(project)
        def read(i):
            owner = i%4
            token, project = tokens[owner], projects[owner]
            result, measurement = call("/projects/"+project["id"],token=token)
            assert result["request"] == project["request"]
            return measurement
        with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
            for wave in range(8):
                metrics.extend(pool.map(read,range(16)))
                if wave < 7:
                    time.sleep(1)
        for i,token in enumerate(tokens):
            call("/projects/"+projects[(i+1)%4]["id"],token=token,expected=404)
        summary = summarize(metrics)
        assert summary["successes"] == 128
        assert summary["p95Ms"] <= 1000 and summary["maxMs"] <= 3000, summary
        health,_ = call("/health")
        assert health["status"] == "ok"
        Path("workspace-performance.json").write_text(json.dumps({"environment":"isolated CI PostgreSQL","concurrency":4,"waves":8,"ownerIsolationChecks":4,"latency":summary},indent=2))
        print("AUTHENTICATED PERFORMANCE ACCEPTANCE PASSED",summary)
    finally:
        for token in tokens:
            call("/accounts/delete","POST",{"currentPassword":PASSWORD,"confirmation":"DELETE"},token,204)

if __name__ == "__main__":
    main()
