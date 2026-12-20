#!/usr/bin/env python3
"""Merges the per-flow JUnit reports into one and prints a Markdown table for the job summary."""
import glob
import os
import sys
import xml.etree.ElementTree as ET

out = sys.argv[1] if len(sys.argv) > 1 else "e2e-out"
rows = []
if os.path.exists(f"{out}/results.tsv"):
    rows = [l.rstrip("\n").split("\t") for l in open(f"{out}/results.tsv") if l.strip()]

suites = ET.Element("testsuites", name="Rhylotic e2e")
for f in sorted(glob.glob(f"{out}/junit/*.xml")):
    try:
        root = ET.parse(f).getroot()
    except ET.ParseError:
        continue
    for s in ([root] if root.tag == "testsuite" else root.findall("testsuite")):
        suites.append(s)
ET.ElementTree(suites).write(f"{out}/junit-report.xml", encoding="utf-8", xml_declaration=True)

def failure_of(name):
    try:
        root = ET.parse(f"{out}/junit/{name}.xml").getroot()
        for f in root.iter("failure"):
            return (f.get("message") or f.text or "").strip().splitlines()[0][:160]
    except Exception:
        pass
    return ""

print("## End-to-end journeys (Maestro on an API 34 emulator)\n")
print("| Flow | Result | Time | Video | First failure |")
print("|---|---|---|---|---|")
for name, result, secs in rows:
    mark = "pass" if result == "passed" else "**FAIL**"
    video = f"videos/{name}.mp4" if os.path.exists(f"{out}/videos/{name}.mp4") else "-"
    why = ""
    if result != "passed":
        why = failure_of(name)
        if not why and os.path.exists(f"{out}/checks/{name}.log"):
            why = "host check: " + (open(f"{out}/checks/{name}.log").read().strip().splitlines() or [""])[0][:160]
    print(f"| {name} | {mark} | {secs}s | {video} | {why} |")
passed = sum(1 for r in rows if r[1] == "passed")
print(f"\n{passed} of {len(rows)} passed.")
