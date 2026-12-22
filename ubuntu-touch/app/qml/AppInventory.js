// The app list: reading .desktop files, naming, launching, sorting and searching. No Qt imports (node-tested).

// Where a Lomiri device keeps the entries of its app drawer.
//  - user: one file per app from the OpenStore, "<package>_<app>_<version>.desktop", written when it is installed;
//  - system: the apps that come with Ubuntu Touch, next to many that are not meant for a phone.
var DIRS = [
    { url: "file:///home/phablet/.local/share/applications", system: false },
    { url: "file:///usr/share/applications", system: true }
];
var SELF = "liftoff.mbaliga";

// Reads the [Desktop Entry] group. [locale] ("de_DE") picks a translated name when the file has one. Null without that group.
function parseDesktopEntry(text, locale) {
    var lines = String(text).split(/\r?\n/), inGroup = false, found = false, e = {};
    for (var i = 0; i < lines.length; i++) {
        var l = lines[i].trim();
        if (l === "" || l[0] === "#") continue;
        if (l[0] === "[") { inGroup = (l === "[Desktop Entry]"); found = found || inGroup; continue; }
        if (!inGroup) continue;
        var eq = l.indexOf("="); if (eq < 0) continue;
        e[l.slice(0, eq).trim()] = l.slice(eq + 1).trim();
    }
    if (!found) return null;
    var lang = String(locale || "").split(".")[0];
    var name = e["Name[" + lang + "]"] || e["Name[" + lang.split("_")[0] + "]"] || e.Name || "";
    function yes(k) { return /^true$/i.test(e[k] || ""); }
    return { name: name, icon: e.Icon || "", exec: e.Exec || "", type: e.Type || "Application",
             noDisplay: yes("NoDisplay"), hidden: yes("Hidden"), touch: yes("X-Lomiri-Touch") || yes("X-Ubuntu-Touch"),
             path: e.Path || "", keywords: (e.Keywords || "").split(";").filter(Boolean),
             onlyShowIn: (e.OnlyShowIn || "").split(";").filter(Boolean), notShowIn: (e.NotShowIn || "").split(";").filter(Boolean) };
}

// Whether the phone's own drawer would list it. System entries count only when marked for touch.
function isListable(e, system) {
    if (!e || e.type !== "Application" || e.name === "" || e.noDisplay || e.hidden) return false;
    if (e.onlyShowIn.length && !e.onlyShowIn.some(function (d) { return d === "Lomiri" || d === "Unity"; })) return false;
    if (e.notShowIn.indexOf("Lomiri") >= 0) return false;
    return !system || e.touch;
}

var CLICK = /^([a-z0-9][a-z0-9+.-]*)_([a-zA-Z0-9][a-zA-Z0-9+.-]*)_([0-9][A-Za-z0-9.+~:-]*)$/;
function clickParts(file) { return CLICK.exec(String(file).replace(/\.desktop$/, "")); }

// The same app keeps its id when it is updated: the version is left out.
function idOf(file) { var m = clickParts(file); return m ? m[1] + "_" + m[2] : String(file).replace(/\.desktop$/, ""); }

// What to hand to the system to open it: appid:// for an app from the OpenStore, application:/// for one that came with the system.
function launchUrl(file) {
    var m = clickParts(file);
    if (m) return "appid://" + m[1] + "/" + m[2] + "/" + m[3];
    return /^[A-Za-z0-9][A-Za-z0-9+._-]*\.desktop$/.test(file) ? "application:///" + file : "";
}
// The app's page in the OpenStore; "" for a system app.
function storeUrl(file) { var m = clickParts(file); return m ? "openstore://app/" + m[1] : ""; }

// The picture to draw: a file, a name from the icon theme (only when the toolkit that knows it is loaded), or nothing.
function iconSource(e, themed) {
    var i = e.icon;
    if (i === "") return "";
    if (i[0] === "/") return "file://" + encodeURI(i);
    if (/\.(svg|png|jpg|jpeg)$/i.test(i)) return e.path ? "file://" + encodeURI(e.path.replace(/\/$/, "") + "/" + i) : "";
    return themed ? "image://theme/" + encodeURIComponent(i) : "";
}

// One entry of the app list from a file; null when it is not to be listed.
function entry(file, text, system, locale) {
    var e = parseDesktopEntry(text, locale);
    if (!isListable(e, system)) return null;
    var id = idOf(file);
    if (id.indexOf(SELF + "_") === 0) return null; // Liftoff itself
    e.id = id; e.file = file; e.system = system;
    return e;
}

// A user's own entry wins over a system one with the same id; the newest version of a click wins over a leftover older one.
function merge(list) {
    var byId = {};
    list.forEach(function (e) {
        var o = byId[e.id];
        if (!o || (o.system && !e.system) || (o.system === e.system && compareVersions(e.file, o.file) > 0)) byId[e.id] = e;
    });
    return sortEntries(Object.keys(byId).map(function (k) { return byId[k]; }));
}
function compareVersions(a, b) {
    var x = clickParts(a), y = clickParts(b);
    if (!x || !y) return 0;
    var p = x[3].split(/[.~+:-]/), q = y[3].split(/[.~+:-]/);
    for (var i = 0; i < Math.max(p.length, q.length); i++) {
        var m = parseInt(p[i] || "0", 10) || 0, n = parseInt(q[i] || "0", 10) || 0;
        if (m !== n) return m - n;
    }
    return 0;
}

function sortEntries(list) {
    return list.slice().sort(function (a, b) {
        var x = a.name.toLowerCase(), y = b.name.toLowerCase();
        return x < y ? -1 : x > y ? 1 : (a.file < b.file ? -1 : a.file > b.file ? 1 : 0);
    });
}

// What a scope shows. Favourites keep the person's order, recent is newest first, all is A to Z. Hidden apps are in none.
function scoped(list, state) {
    var shown = list.filter(function (e) { return state.hidden.indexOf(e.id) < 0; });
    if (state.scope === "favourites") {
        return state.favourites.map(function (id) { return shown.filter(function (e) { return e.id === id; })[0]; }).filter(Boolean);
    }
    if (state.scope === "recent") {
        return shown.filter(function (e) { return state.launches[e.id]; })
                    .sort(function (a, b) { return state.launches[b.id].t - state.launches[a.id].t; });
    }
    return shown;
}

// Radar: the start of the name, then the start of a later word, then initials, then anywhere, then keywords. Opened more often comes first within a rank.
function rank(e, q) {
    var n = e.name.toLowerCase(), words = n.split(/[\s\-_.]+/).filter(Boolean);
    if (n === q) return 0;
    if (n.indexOf(q) === 0) return 1;
    if (words.some(function (w) { return w.indexOf(q) === 0; })) return 2;
    if (q.length > 1 && words.length > 1 && words.map(function (w) { return w[0]; }).join("").indexOf(q) === 0) return 3;
    if (n.indexOf(q) > 0) return 4;
    if ((e.keywords || []).some(function (k) { return k.toLowerCase().indexOf(q) === 0; })) return 5;
    return -1;
}
function search(list, query, launches) {
    var q = String(query).trim().toLowerCase(), used = launches || {};
    if (!q) return [];
    return list.map(function (e) { return { e: e, r: rank(e, q), n: used[e.id] ? used[e.id].n : 0 }; })
               .filter(function (x) { return x.r >= 0; })
               .sort(function (a, b) { return a.r - b.r || b.n - a.n || (a.e.name.toLowerCase() < b.e.name.toLowerCase() ? -1 : 1); })
               .map(function (x) { return x.e; });
}
function webUrl(query) { return "https://duckduckgo.com/?q=" + encodeURIComponent(String(query).trim()); }

if (typeof module !== "undefined" && module.exports) {
    module.exports = { DIRS: DIRS, SELF: SELF, parseDesktopEntry: parseDesktopEntry, isListable: isListable, idOf: idOf, launchUrl: launchUrl, storeUrl: storeUrl,
        iconSource: iconSource, entry: entry, merge: merge, compareVersions: compareVersions, sortEntries: sortEntries, scoped: scoped, search: search, webUrl: webUrl };
}
