# M33 performance acceptance

The existing constrained-container benchmark enforces 512 MiB / 1 CPU, 32 concurrent-review samples at concurrency eight, p95 <= 1000 ms, maximum <= 3000 ms, compressed initial assets <= 150000 bytes, large-input correctness and health recovery. The sustained reliability gate exercises 120 mixed fallback/local requests. The PostgreSQL integration test checks bounded pool exhaustion and recovery.

The new authenticated benchmark uses four distinct owners, 128 successful reads across eight waves, exact source equality, cross-owner denial and cleanup. It enforces the same latency thresholds on the isolated CI runner. This is not a production capacity estimate or a provider latency guarantee. Production acceptance is M34.
