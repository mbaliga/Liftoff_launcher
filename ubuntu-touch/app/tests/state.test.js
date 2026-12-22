"use strict";
const test = require("node:test"), assert = require("node:assert/strict");
const S = require("../qml/State.js"), T = require("../qml/Themes.js");

test("what is saved comes back the same", () => {
  let s = S.defaults();
  s = S.set(s, "view", "globe"); s = S.set(s, "theme", "paper"); s = S.set(s, "size", 1.2); s = S.set(s, "onboarded", true);
  s = S.toggleFavourite(s, "a"); s = S.toggleFavourite(s, "b"); s = S.hide(s, "c"); s = S.recordLaunch(s, "a", 1700000000000);
  assert.deepEqual(S.decode(S.encode(s)), s);
});
test("nothing saved, damaged text and wrong types give the defaults, field by field", () => {
  for (const bad of ["", "{", "null", "[]", "7"]) assert.deepEqual(S.decode(bad), S.defaults(), bad);
  const s = S.decode(JSON.stringify({ view: "cube", theme: "black", size: "big", curve: 9, labels: "yes", favourites: ["x", 3, "x", ""], hidden: {}, launches: { a: { n: 2, t: 5 }, b: null, c: { n: -1, t: 0 } } }));
  assert.deepEqual([s.view, s.theme, s.size, s.curve, s.labels], ["arc", "black", 1, 1, true]);
  assert.deepEqual([s.favourites, s.hidden, s.launches], [["x"], [], { a: { n: 2, t: 5 } }]);
});
test("changes make a new object and leave the old one alone", () => {
  const a = S.defaults(), b = S.recordLaunch(S.toggleFavourite(a, "x"), "x", 5);
  assert.deepEqual(a, S.defaults());
  assert.deepEqual(b.favourites, ["x"]); assert.deepEqual(b.launches.x, { n: 1, t: 5 });
  assert.deepEqual(S.toggleFavourite(b, "x").favourites, []);
});
test("hiding takes an app out of the favourites; moving stays inside the list", () => {
  let s = ["a", "b", "c"].reduce(S.toggleFavourite, S.defaults());
  assert.deepEqual(S.moveFavourite(s, "c", -1).favourites, ["a", "c", "b"]);
  assert.deepEqual(S.moveFavourite(s, "a", 1).favourites, ["b", "a", "c"]);
  assert.equal(S.moveFavourite(s, "a", -1), s); assert.equal(S.moveFavourite(s, "z", 1), s);
  s = S.hide(s, "b"); assert.deepEqual([s.favourites, s.hidden], [["a", "c"], ["b"]]);
  assert.deepEqual(S.hide(s, "b").hidden, ["b"]);
});
test("the launch record is bounded and drops the oldest", () => {
  let s = S.defaults();
  for (let i = 0; i < S.MAX_RECENT + 5; i++) s = S.recordLaunch(s, "app" + i, 1000 + i);
  assert.equal(Object.keys(s.launches).length, S.MAX_RECENT);
  assert.equal(s.launches.app0, undefined); assert.ok(s.launches["app" + (S.MAX_RECENT + 4)]);
});
test("reset keeps what the person made", () => {
  let s = S.set(S.set(S.defaults(), "theme", "paper"), "onboarded", true);
  s = S.recordLaunch(S.hide(S.toggleFavourite(s, "a"), "b"), "a", 9);
  const r = S.reset(s);
  assert.equal(r.theme, "night"); assert.equal(r.onboarded, true);
  assert.deepEqual([r.favourites, r.hidden, r.launches], [["a"], ["b"], { a: { n: 1, t: 9 } }]);
});
test("text is readable in every theme and accent, on both ends of the background", () => {
  for (const theme of S.THEMES) for (const accent of S.ACCENTS) {
    const c = T.colours(theme, accent);
    for (const bg of [c.top, c.bottom]) {
      assert.ok(T.contrast(c.ink, bg) >= 7, `${theme} ink`);
      assert.ok(T.contrast(c.dim, bg) >= 4.5, `${theme} dim ${T.contrast(c.dim, bg)}`);
      assert.ok(T.contrast(c.accent, bg) >= 4.5, `${theme} ${accent} ${T.contrast(c.accent, bg)}`);
    }
  }
});
