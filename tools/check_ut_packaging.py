#!/usr/bin/env python3
"""Static checks of the Ubuntu Touch app's package files and sources (needs no Clickable and no device).
Run: python3 tools/check_ut_packaging.py   -> exit 1 and one line per problem."""
import configparser
import json
import pathlib
import re
import sys

APP = pathlib.Path(__file__).resolve().parent.parent / "ubuntu-touch" / "app"
problems = []


def need(ok, what):
    if not ok:
        problems.append(what)


man = json.loads((APP / "manifest.json.in").read_text())
for k in ("name", "title", "version", "maintainer", "framework", "architecture", "hooks"):
    need(k in man, f"manifest: {k} is missing")
need(man["architecture"] == "@CLICK_ARCH@" and man["framework"] == "@CLICK_FRAMEWORK@", "manifest: Clickable fills in architecture and framework")
need(man["title"] == "Liftoff", "manifest: the title is Liftoff")
hook = man["hooks"]["liftoff"]

aa = json.loads((APP / hook["apparmor"]).read_text())
# Unconfined on purpose: a confined click may not read other apps' .desktop files, which is the whole app list (ubuntu-touch/README.md).
need(aa.get("template") == "unconfined", "apparmor: without the unconfined template Liftoff cannot list apps")
need(aa.get("policy_groups") == [], "apparmor: no policy groups; in particular no networking, Liftoff makes no connections itself")
need(str(aa.get("policy_version")) == "20.04", "apparmor: policy_version belongs to the framework ubuntu-sdk-20.04")

cp = configparser.ConfigParser(interpolation=None, strict=True)
cp.optionxform = str
cp.read(APP / hook["desktop"], encoding="utf-8")
entry = cp["Desktop Entry"]
for k in ("Name", "Exec", "Icon", "Type"):
    need(k in entry, f"desktop: {k} is missing")
need(entry.get("Terminal") == "false", "desktop: Terminal must be false")
need("QML_XHR_ALLOW_FILE_READ=1" in entry["Exec"] and "qml/Main.qml" in entry["Exec"], "desktop: Exec runs qml/Main.qml and lets QML read local files")
need((APP / entry["Icon"]).is_file(), "desktop: the icon file is missing")

cmake = (APP / "CMakeLists.txt").read_text()
for part in ("manifest.json.in RENAME manifest.json", hook["apparmor"], hook["desktop"], "DIRECTORY qml assets"):
    need(part in cmake, f"CMakeLists does not install {part}")
need("builder: pure-qml-cmake" in (APP / "clickable.yaml").read_text(), "clickable.yaml: builder")

main = (APP / "qml" / "Main.qml").read_text(encoding="utf-8")
need(f'version: "{man["version"]}"' in main, "Main.qml and the manifest name different versions")
need(f'"{man["name"]}"' in main and f'SELF = "{man["name"]}"' in (APP / "qml" / "AppInventory.js").read_text(), "the click name is not the same everywhere")
for f in sorted((APP / "qml").iterdir()):
    text = f.read_text(encoding="utf-8")
    # The toolkit is only asked for its grid unit, and only at run time, so the app also runs where there is none.
    need(not re.search(r"^\s*import\s+(Lomiri|Ubuntu)\.", text, re.M), f"{f.name}: imports the toolkit directly")
    need(not re.search(r"QtWebEngine|QtNetwork|WebSocket", text), f"{f.name}: uses the network")
    need(not re.search(r"\bdemo\b|coming soon|TODO|placeholder", text, re.I), f"{f.name}: unfinished or demo text")
    for url in re.findall(r"https?://[^\s\"']+", text):
        need(url.startswith("https://duckduckgo.com/"), f"{f.name}: unexpected address {url}")

if problems:
    print("\n".join("FAIL " + p for p in problems))
    sys.exit(1)
print("ubuntu-touch packaging checks: OK")
