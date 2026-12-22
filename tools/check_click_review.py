#!/usr/bin/env python3
"""Reads what click-review printed (file argument or stdin) and fails on every error except the one Liftoff expects:
the package is unconfined, which the OpenStore looks at by hand. Fails too when click-review did not run."""
import re
import sys

text = open(sys.argv[1], encoding="utf-8").read() if len(sys.argv) > 1 else sys.stdin.read()
text = re.sub(r"\x1b\[[0-9;]*m", "", text)
if not re.search(r"\.click: (pass|FAIL)", text):
    sys.exit("click-review gave no verdict")
section, found = "", []
for line in text.splitlines():
    if line.strip() in ("Errors", "Warnings", "Info"):
        section = line.strip()
    elif section == "Errors" and line.startswith(" - "):
        found.append([line[3:].strip()])
    elif section == "Errors" and found and re.match(r"\s", line) and line.strip():
        found[-1].append(line.strip())
    elif re.search(r"\.click: (pass|FAIL)", line):
        section = ""
expected = [f for f in found if f[0].startswith("security:template_valid") and "REVIEW) 'unconfined' not allowed" in " ".join(f)]
other = [f for f in found if f not in expected]
for f in other:
    print("FAIL " + " ".join(f))
if len(expected) != 1:
    print(f"FAIL expected exactly one review note about 'unconfined', saw {len(expected)}")
if other or len(expected) != 1:
    sys.exit(1)
print("click-review: only the expected manual review (unconfined)")
