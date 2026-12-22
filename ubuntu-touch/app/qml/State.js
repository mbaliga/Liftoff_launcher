// What Liftoff remembers, as one plain object. No Qt imports (node-tested); Main.qml stores it as JSON.
// Reading is tolerant: an unknown or damaged value falls back to its default, field by field.

var VIEWS = ["arc", "globe"];
var SCOPES = ["all", "favourites", "recent"];
var THEMES = ["night", "black", "paper"];
var ACCENTS = ["violet", "lime", "cyan", "coral"];
var CLOCKS = ["system", "12", "24"];
var MAX_RECENT = 60;

function defaults() {
    return { v: 1, onboarded: false, view: "arc", scope: "all", theme: "night", accent: "violet", clock: "system",
             size: 1.0, curve: 0.6, labels: true, drift: true, webSearch: true,
             favourites: [], hidden: [], launches: {} };
}

function pick(v, allowed, d) { return allowed.indexOf(v) >= 0 ? v : d; }
function num(v, lo, hi, d) { return typeof v === "number" && isFinite(v) ? Math.max(lo, Math.min(hi, v)) : d; }
function flag(v, d) { return typeof v === "boolean" ? v : d; }
function ids(v) {
    var out = [];
    if (Object.prototype.toString.call(v) === "[object Array]")
        for (var i = 0; i < v.length; i++) if (typeof v[i] === "string" && v[i] !== "" && out.indexOf(v[i]) < 0) out.push(v[i]);
    return out;
}

function decode(text) {
    var d = defaults(), s = null;
    try { s = JSON.parse(text); } catch (e) { return d; }
    if (!s || typeof s !== "object") return d;
    d.onboarded = flag(s.onboarded, d.onboarded);
    d.view = pick(s.view, VIEWS, d.view);
    d.scope = pick(s.scope, SCOPES, d.scope);
    d.theme = pick(s.theme, THEMES, d.theme);
    d.accent = pick(s.accent, ACCENTS, d.accent);
    d.clock = pick(s.clock, CLOCKS, d.clock);
    d.size = num(s.size, 0.75, 1.35, d.size);
    d.curve = num(s.curve, 0, 1, d.curve);
    d.labels = flag(s.labels, d.labels);
    d.drift = flag(s.drift, d.drift);
    d.webSearch = flag(s.webSearch, d.webSearch);
    d.favourites = ids(s.favourites);
    d.hidden = ids(s.hidden);
    if (s.launches && typeof s.launches === "object")
        for (var k in s.launches) {
            var l = s.launches[k];
            if (l && l.n >= 1 && l.t >= 0 && isFinite(l.n) && isFinite(l.t)) d.launches[k] = { n: Math.floor(l.n), t: +l.t };
        }
    return d;
}

function encode(s) { return JSON.stringify(s); }

// Every change makes a new object, so QML bindings see it.
function copy(s) { return decode(encode(s)); }
function set(s, key, value) { var n = copy(s); n[key] = value; return copy(n); }

function toggled(list, id) { var i = list.indexOf(id), n = list.slice(); if (i < 0) n.push(id); else n.splice(i, 1); return n; }
function toggleFavourite(s, id) { return set(s, "favourites", toggled(s.favourites, id)); }
function hide(s, id) { var n = set(s, "favourites", s.favourites.filter(function (x) { return x !== id; })); return n.hidden.indexOf(id) < 0 ? set(n, "hidden", n.hidden.concat([id])) : n; }
function unhide(s, id) { return set(s, "hidden", s.hidden.filter(function (x) { return x !== id; })); }

// Moves a favourite one place earlier (by = -1) or later (by = 1).
function moveFavourite(s, id, by) {
    var l = s.favourites.slice(), i = l.indexOf(id), j = i + by;
    if (i < 0 || j < 0 || j >= l.length) return s;
    l.splice(i, 1); l.splice(j, 0, id);
    return set(s, "favourites", l);
}

function recordLaunch(s, id, now) {
    var n = copy(s), l = n.launches[id] || { n: 0, t: 0 };
    n.launches[id] = { n: l.n + 1, t: now };
    var keys = Object.keys(n.launches);
    if (keys.length > MAX_RECENT) {
        keys.sort(function (a, b) { return n.launches[b].t - n.launches[a].t; });
        keys.slice(MAX_RECENT).forEach(function (k) { delete n.launches[k]; });
    }
    return n;
}

// The settings back to their defaults; what the person made (favourites, hidden apps, first run done) stays.
function reset(s) {
    var d = defaults();
    d.onboarded = s.onboarded; d.favourites = s.favourites.slice(); d.hidden = s.hidden.slice(); d.launches = copy(s).launches;
    return d;
}

if (typeof module !== "undefined" && module.exports) {
    module.exports = { VIEWS: VIEWS, SCOPES: SCOPES, THEMES: THEMES, ACCENTS: ACCENTS, CLOCKS: CLOCKS, MAX_RECENT: MAX_RECENT,
        defaults: defaults, decode: decode, encode: encode, set: set, toggleFavourite: toggleFavourite, hide: hide, unhide: unhide,
        moveFavourite: moveFavourite, recordLaunch: recordLaunch, reset: reset };
}
