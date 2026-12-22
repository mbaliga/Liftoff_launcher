#!/usr/bin/env python3
"""Print the identity a Play bundle (.aab) really carries, read from the bundle itself: application ID, version code and name,
SDK levels, permissions and the certificate that signed it. No dependencies (bundletool needs a download).

Usage: python3 tools/aab_info.py app-release.aab [--expect-id com.asoc.liftoff] [--above 636] [--not-debug-key]
Exits 1 when an expectation does not hold.
"""
import argparse
import subprocess
import sys
import zipfile


def varint(b, i):
    r = s = 0
    while True:
        c = b[i]
        i += 1
        r |= (c & 127) << s
        s += 7
        if not c & 128:
            return r, i


def fields(b):
    """The (field number, value) pairs of one protobuf message."""
    i = 0
    while i < len(b):
        key, i = varint(b, i)
        kind = key & 7
        if kind == 0:
            v, i = varint(b, i)
        elif kind == 2:
            n, i = varint(b, i)
            v = b[i:i + n]
            i += n
        elif kind == 5:
            v = b[i:i + 4]
            i += 4
        elif kind == 1:
            v = b[i:i + 8]
            i += 8
        else:
            raise ValueError(f"unexpected wire type {kind}")
        yield key >> 3, v


def elements(node):
    """Every XML element of an aapt.pb.XmlNode as (name, {attribute: value})."""
    for f, v in fields(node):
        if f != 1:  # XmlNode.element
            continue
        name, attrs, children = "", {}, []
        for g, w in fields(v):
            if g == 3:
                name = w.decode()
            elif g == 4:
                a = dict(fields(w))
                attrs[a.get(2, b"").decode()] = a.get(3, b"").decode()
            elif g == 5:
                children.append(w)
        yield name, attrs
        for c in children:
            yield from elements(c)


p = argparse.ArgumentParser()
p.add_argument("aab")
p.add_argument("--expect-id")
p.add_argument("--above", type=int)
p.add_argument("--not-debug-key", action="store_true")
args = p.parse_args()

with zipfile.ZipFile(args.aab) as z:
    tree = list(elements(z.read("base/manifest/AndroidManifest.xml")))
manifest = next(a for n, a in tree if n == "manifest")
sdk = next(a for n, a in tree if n == "uses-sdk")
app_id, code = manifest["package"], int(manifest["versionCode"])
print(f"applicationId={app_id}")
print(f"versionCode={code}")
print(f"versionName={manifest.get('versionName')}")
print(f"minSdk={sdk.get('minSdkVersion')} targetSdk={sdk.get('targetSdkVersion')}")
print("permissions:")
for n, a in tree:
    if n == "uses-permission":
        print(f"  {a.get('name')}")

cert = subprocess.run(["keytool", "-printcert", "-jarfile", args.aab], capture_output=True, text=True).stdout
debug_key = "CN=Android Debug" in cert
sha = next((line.strip() for line in cert.splitlines() if "SHA256:" in line), "no certificate read")
print(f"signed with {'the DEBUG key' if debug_key else 'a release key'}; {sha}")

problems = []
if args.expect_id and app_id != args.expect_id:
    problems.append(f"application ID is {app_id}, not {args.expect_id}")
if args.above is not None and code <= args.above:
    problems.append(f"version code {code} is not above {args.above}")
if args.not_debug_key and (debug_key or "SHA256:" not in cert):
    problems.append("not signed with a release key")
for x in problems:
    print("PROBLEM:", x)
sys.exit(1 if problems else 0)
