#!/usr/bin/env python3
"""Print a readable summary of Gradle's JUnit XML results: totals per module, every failure with its message, slowest classes.

Reports only: the exit code is always 0, the Gradle task itself decides whether the job passes.
Usage: python3 tools/ci_test_summary.py [root]
"""
import pathlib
import sys
import xml.etree.ElementTree as ET

root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")
totals, failures, classes = {}, [], []
for f in sorted(root.glob("*/build/test-results/*/TEST-*.xml")):
    module = f.relative_to(root).parts[0]
    suite = ET.parse(f).getroot()
    t = totals.setdefault(module, [0, 0, 0, 0.0])
    t[0] += int(suite.get("tests", 0))
    t[1] += int(suite.get("failures", 0)) + int(suite.get("errors", 0))
    t[2] += int(suite.get("skipped", 0))
    t[3] += float(suite.get("time", 0))
    classes.append((float(suite.get("time", 0)), module, suite.get("name")))
    for case in suite.iter("testcase"):
        for bad in list(case.findall("failure")) + list(case.findall("error")):
            failures.append((module, case.get("classname"), case.get("name"), case.get("time"), (bad.text or bad.get("message") or "").strip()))

print("module                 tests  failed  skipped  seconds")
for m, (n, bad, skipped, secs) in sorted(totals.items()):
    print(f"{m:22} {n:6} {bad:7} {skipped:8} {secs:8.0f}")
for module, cls, name, secs, text in failures:
    print(f"\nFAILED {module} {cls}.{name} ({secs}s)")
    print("\n".join("    " + line for line in text.splitlines()[:30]))
print("\nSlowest classes:")
for secs, module, name in sorted(classes, reverse=True)[:12]:
    print(f"  {secs:7.1f}s {module} {name}")
