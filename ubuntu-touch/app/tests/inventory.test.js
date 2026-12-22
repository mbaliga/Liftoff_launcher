"use strict";
const test = require("node:test"), assert = require("node:assert/strict"), fs = require("fs"), path = require("path");
const I = require("../qml/AppInventory.js");
const S = require("../qml/State.js");
const names = l => l.map(e => e.name);

function folder(dir, system, locale) {
  const d = path.join(__dirname, "files", dir);
  return fs.readdirSync(d).filter(f => f.endsWith(".desktop")).map(f => I.entry(f, fs.readFileSync(path.join(d, f), "utf8"), system, locale)).filter(Boolean);
}
const phone = (locale = "en_GB") => I.merge(folder("user", false, locale).concat(folder("system", true, locale)));

test("the list is what the phone's own drawer would show: no hidden entries, no desktop-only system apps, not Liftoff itself", () => {
  assert.deepEqual(names(phone()), ["Camera", "Dekko", "Morph Browser", "System Settings", "TELEports", "Writer"]);
});
test("only the Desktop Entry group counts, and a file without one is no app", () => {
  const e = I.parseDesktopEntry("# c\n[Desktop Entry]\nName=Clock\nIcon=clock\nExec=clock %u\nType=Application\n\n[Desktop Action x]\nName=Other\n");
  assert.deepEqual([e.name, e.icon, e.exec], ["Clock", "clock", "clock %u"]);
  assert.equal(I.parseDesktopEntry("Name=x\n"), null);
  assert.equal(I.entry("x.desktop", "", false), null);
});
test("names follow the phone's language, exact region first", () => {
  const text = "[Desktop Entry]\nType=Application\nName=Notes\nName[pt]=Notas\nName[pt_BR]=Anotações\n";
  assert.equal(I.parseDesktopEntry(text, "pt_BR").name, "Anotações");
  assert.equal(I.parseDesktopEntry(text, "pt_PT").name, "Notas");
  assert.equal(I.parseDesktopEntry(text, "fr_FR").name, "Notes");
  assert.ok(names(phone("de_DE")).includes("Schreiber"));
});
test("NoDisplay, Hidden, links, nameless entries and other desktops' entries are left out", () => {
  const ok = extra => I.isListable(I.parseDesktopEntry(`[Desktop Entry]\nName=A\nType=Application\n${extra}\n`), false);
  assert.equal(ok(""), true);
  for (const extra of ["NoDisplay=true", "Hidden=True", "Type=Link", "OnlyShowIn=GNOME;", "NotShowIn=Lomiri;KDE;"]) assert.equal(ok(extra), false, extra);
  assert.equal(ok("OnlyShowIn=Lomiri;"), true);
  assert.equal(I.isListable(I.parseDesktopEntry("[Desktop Entry]\nType=Application\n"), false), false);
});
test("an app keeps its id across updates, and the newest of two versions is the one opened", () => {
  assert.equal(I.idOf("dekko.dekkoproject_dekko_0.6.22.desktop"), "dekko.dekkoproject_dekko");
  assert.equal(I.idOf("dekko.dekkoproject_dekko_0.7.0.desktop"), "dekko.dekkoproject_dekko");
  assert.equal(I.idOf("morph-browser.desktop"), "morph-browser");
  assert.equal(phone().find(e => e.name === "TELEports").file, "teleports.ubports_teleports_1.20.1.desktop");
});
test("what the system is asked to open", () => {
  assert.equal(I.launchUrl("dekko.dekkoproject_dekko_0.6.22.desktop"), "appid://dekko.dekkoproject/dekko/0.6.22");
  assert.equal(I.launchUrl("morph-browser.desktop"), "application:///morph-browser.desktop");
  assert.equal(I.launchUrl("../evil.desktop"), "");
  assert.equal(I.launchUrl("no suffix"), "");
  assert.equal(I.storeUrl("dekko.dekkoproject_dekko_0.6.22.desktop"), "openstore://app/dekko.dekkoproject");
  assert.equal(I.storeUrl("morph-browser.desktop"), "");
});
test("icons: a path, a file beside the app, a theme name only where the theme is known", () => {
  assert.equal(I.iconSource({ icon: "/opt/a b/i.svg", path: "" }, false), "file:///opt/a%20b/i.svg");
  assert.equal(I.iconSource({ icon: "assets/i.png", path: "/opt/x/" }, false), "file:///opt/x/assets/i.png");
  assert.equal(I.iconSource({ icon: "camera-app", path: "" }, true), "image://theme/camera-app");
  assert.equal(I.iconSource({ icon: "camera-app", path: "" }, false), "");
  assert.equal(I.iconSource({ icon: "", path: "" }, true), "");
});
test("Radar ranks the start of a name, later words, initials, anywhere, keywords", () => {
  const l = phone();
  assert.deepEqual(names(I.search(l, "se")), ["System Settings", "Morph Browser"]);
  assert.deepEqual(names(I.search(l, "mb")), ["Morph Browser"]);
  assert.deepEqual(names(I.search(l, "telegram")), ["TELEports"]);
  assert.deepEqual(names(I.search(l, "te")), ["TELEports", "System Settings", "Writer"]);
  assert.deepEqual(names(I.search(l, "")), []);
  assert.deepEqual(names(I.search(l, "zzz")), []);
  const used = { "uwriter.sverzegnassi_uwriter": { n: 5, t: 1 } };
  assert.deepEqual(names(I.search(l, "te", used)), ["TELEports", "Writer", "System Settings"], "opened more often comes first within a rank");
  assert.equal(I.webUrl(" a&b c "), "https://duckduckgo.com/?q=a%26b%20c");
});
test("scopes: favourites in the person's order, recent newest first, hidden apps nowhere", () => {
  const l = phone(); let s = S.defaults();
  for (const id of ["morph-browser", "lomiri-camera-app", "gone.app_gone"]) s = S.toggleFavourite(s, id);
  s = S.recordLaunch(S.recordLaunch(s, "morph-browser", 10), "dekko.dekkoproject_dekko", 20);
  const show = (scope, st = s) => names(I.scoped(l, S.set(st, "scope", scope)));
  assert.deepEqual(show("favourites"), ["Morph Browser", "Camera"], "an app that is no longer installed is skipped, not lost");
  assert.deepEqual(show("recent"), ["Dekko", "Morph Browser"]);
  const h = S.hide(s, "morph-browser");
  assert.deepEqual(show("favourites", h), ["Camera"]);
  assert.deepEqual(show("recent", h), ["Dekko"]);
  assert.ok(!show("all", h).includes("Morph Browser"));
  assert.ok(show("all", S.unhide(h, "morph-browser")).includes("Morph Browser"));
});
