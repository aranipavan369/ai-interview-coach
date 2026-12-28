"""Hit rate@k against a running service: python eval/run.py eval/cases.json"""
import json
import sys

import httpx

URL = "http://localhost:8001"
data = json.load(open(sys.argv[1]))
ctx = httpx.post(f"{URL}/documents", json={"resume": data["resume"]}, timeout=120).json()["context_id"]
for k in (1, 2, 4):
    hits = 0
    for case in data["cases"]:
        res = httpx.post(f"{URL}/retrieve", json={"context_id": ctx, "query": case["query"], "k": k}, timeout=60)
        hits += any(case["expect"].lower() in c["content"].lower() for c in res.json()["chunks"])
    print(f"hit@{k}: {hits}/{len(data['cases'])}")
