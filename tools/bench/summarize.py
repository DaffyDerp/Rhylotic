#!/usr/bin/env python3
"""Turns Macrobenchmark JSON results under a build directory into a Markdown table, with each
number set against its Phase 4 target."""
import glob
import json
import os
import sys

root = sys.argv[1] if len(sys.argv) > 1 else "benchmark/build"
files = glob.glob(os.path.join(root, "**", "*benchmarkData.json"), recursive=True)
print("## Rhylotic macrobenchmarks\n")
if not files:
    print("No benchmark results were produced.")
    sys.exit(0)
device = None
rows = []
for f in files:
    data = json.load(open(f))
    device = device or data.get("context", {}).get("build", {})
    for b in data.get("benchmarks", []):
        name = f"{b.get('className', '').split('.')[-1]}.{b.get('name')}"
        for metric, v in b.get("metrics", {}).items():
            rows.append((name, metric, v.get("median"), v.get("minimum"), v.get("maximum")))
        for metric, v in b.get("sampledMetrics", {}).items():
            rows.append((name, metric + " P50", v.get("P50"), None, None))
            rows.append((name, metric + " P90", v.get("P90"), None, None))
            rows.append((name, metric + " P99", v.get("P99"), None, None))
if device:
    print(f"Device: {device.get('model', '?')} (API {device.get('version', {}).get('sdk', '?')}), emulator numbers: slower and noisier than a phone.\n")
targets = {
    "timeToInitialDisplayMs": "< 400 ms",
    "frameOverrunMs P90": "<= 0 (no janky frames)",
    "frameDurationCpuMs P90": "< 8.3 ms (Web) / < 4 ms (Garden)",
}
print("| Benchmark | Metric | Median / value | Min | Max | Target |")
print("|---|---|---|---|---|---|")
for name, metric, med, lo, hi in rows:
    fmt = lambda x: "" if x is None else f"{x:.1f}"
    print(f"| {name} | {metric} | {fmt(med)} | {fmt(lo)} | {fmt(hi)} | {targets.get(metric, '')} |")
