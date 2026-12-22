import QtQuick 2.12
import QtTest 1.12
import "../qml"

// The whole app, run on a folder of .desktop files like the ones on a phone. Nothing is really opened: [asked] holds what would be.
Item {
    id: bench
    width: 400; height: 760

    Component { id: liftoff; Main { width: bench.width; height: bench.height; persist: false; dirs: bench.dirs; opener: function (url) { bench.asked = bench.asked.concat([url]); return bench.answers; } } }
    property var dirs: [{ url: Qt.resolvedUrl("files/user").toString(), system: false }, { url: Qt.resolvedUrl("files/system").toString(), system: true }]
    property var asked: []
    property bool answers: true

    TestCase {
        id: t
        name: "Liftoff"
        when: windowShown

        function init() { bench.asked = []; bench.answers = true; bench.width = 400; bench.height = 760; }
        function start(extra) {
            var s = createTemporaryObject(liftoff, bench, extra || {});
            verify(s !== null);
            tryCompare(s, "status", "ready", 8000);
            return s;
        }
        function past(s) { s.change("onboarded", true); tryVerify(function () { return findChild(s, "first.next") === null; }); return s; }
        function get(s, name) { var o = findChild(s, name); verify(o !== null, name + " is there"); return o; }
        function tap(s, name) {
            var o = get(s, name);
            tryVerify(function () { for (var p = o; p && p !== bench; p = p.parent) if (!p.visible || p.opacity < 1) return false; return true; }, 3000, name + " is on screen");
            wait(20);
            mouseClick(o, o.width / 2, o.height / 2);
        }
        function names(list) { return list.map(function (a) { return a.name; }).join(", "); }

        function test_01_the_first_run_ends_with_the_choices_made() {
            var s = start();
            verify(get(s, "first.title").text !== "");
            tap(s, "first.next");
            var shape = get(s, "first.view");
            tryCompare(shape, "visible", true);
            tap(shape, "choice.globe");
            compare(s.memory.view, "globe");
            tap(get(s, "first.theme"), "choice.paper");
            compare(s.memory.theme, "paper");
            tap(s, "first.next");
            compare(s.memory.onboarded, false);
            tap(s, "first.next");
            compare(s.memory.onboarded, true);
            tryVerify(function () { return findChild(s, "first.next") === null; });
        }
        function test_02_skip_leaves_a_working_home() {
            var s = start();
            tap(s, "first.skip");
            compare(s.memory.onboarded, true);
            compare(s.memory.view, "arc");
            compare(s.entries.length, 6);
        }
        function test_02b_ground_control_is_out_of_the_way_from_the_first_moment() {
            var s = createTemporaryObject(liftoff, bench);
            compare(get(s, "control").visible, false);
            s.width = 700;
            compare(get(s, "control").visible, false);
        }
        function test_03_the_list_is_the_apps_on_the_phone() {
            var s = past(start());
            compare(names(s.apps), "Camera, Dekko, Morph Browser, System Settings, TELEports, Writer");
        }
        function test_04_arc_a_side_card_comes_forward_the_front_one_opens() {
            var s = past(start()), arc = get(s, "arc");
            var front = findChild(arc, "card0");
            verify(front.lay.focus);
            compare(front.lay.offset, 0);
            fuzzyCompare(front.lay.rotY, 0, 1e-9);
            var side = findChild(arc, "card1"), at = null;
            for (var x = arc.width / 2; x < arc.width && at === null; x += 4) if (arc.cardAt(x, arc.centreY) === 1) at = x + 4;
            verify(at !== null, "the next card can be touched");
            waitForRendering(s);
            mouseClick(arc, at, arc.centreY);
            tryCompare(arc, "pos", 1);
            compare(bench.asked.length, 0);
            mouseClick(arc, arc.width / 2, arc.centreY);
            compare(bench.asked.join(), "appid://dekko.dekkoproject/dekko/0.6.22");
            compare(s.memory.launches["dekko.dekkoproject_dekko"].n, 1);
        }
        function test_04b_arc_a_turned_card_is_drawn_whole_and_never_over_another_screen() {
            if (bench.GraphicsInfo.api === GraphicsInfo.Software) skip("this is about depth on a graphics chip; the software renderer has none and gives no picture back here");
            var s = past(start()), arc = get(s, "arc");
            arc.pos = 2; wait(300);
            var plain = grabImage(s), side = 86 * arc.k;
            arc.opacity = 0; wait(50);
            var bare = grabImage(s);
            arc.opacity = 1;
            function edge(x) {
                var card = findChild(arc, "card3"), at = card.mapToItem(s, side / 2 + x * side, side / 2);
                return { x: Math.round(at.x), y: Math.round(at.y) };
            }
            function differs(a, b) { return Math.abs(a.r - b.r) + Math.abs(a.g - b.g) + Math.abs(a.b - b.b) > 0.15; }
            var parts = [-0.45, -0.2, 0.2, 0.45];
            for (var i = 0; i < parts.length; i++) {
                var p = edge(parts[i]);
                verify(differs(plain.pixel(p.x, p.y), bare.pixel(p.x, p.y)), "drawn at " + parts[i] + ", " + p.x + " " + p.y);
            }
            get(s, "control").open = true;
            tryCompare(get(s, "control"), "x", 0);
            wait(50);
            var covered = grabImage(s);
            arc.opacity = 0; wait(50);
            var without = grabImage(s);
            for (i = 0; i < parts.length; i++) {
                p = edge(parts[i]);
                verify(!differs(covered.pixel(p.x, p.y), without.pixel(p.x, p.y)), "nothing of the card shows on top of Ground Control at " + parts[i]);
            }
        }
        function test_05_arc_a_drag_scrubs_and_settles_on_a_card() {
            var s = past(start()), arc = get(s, "arc"), y = arc.centreY;
            waitForRendering(s);
            mousePress(arc, 300, y);
            for (var x = 290; x >= 120; x -= 10) { mouseMove(arc, x, y); wait(10); }
            mouseRelease(arc, 120, y);
            tryVerify(function () { return arc.pos >= 1 && arc.pos === Math.round(arc.pos); }, 3000);
            compare(bench.asked.length, 0, "a drag opens nothing");
        }
        function test_06_globe_every_app_can_be_brought_to_the_front_and_opened() {
            var s = past(start());
            s.change("drift", false);
            s.change("view", "globe");
            var g = get(s, "globe");
            compare(g.count, 6);
            for (var i = 0; i < 6; i++) {
                g.go(i);
                tryCompare(g, "current", i, 2000);
                tryVerify(function () { return g.at(i).pz > 0.999; }, 2000);
                waitForRendering(s);
                mouseClick(g, g.at(i).sx, g.at(i).sy);
                compare(bench.asked.length, i + 1, s.entries[i].name);
            }
        }
        function test_07_radar_a_letter_finds_and_enter_opens() {
            var s = past(start()), r = get(s, "radar");
            s.forceActiveFocus();
            keyClick("m");
            compare(r.open, true);
            keyClick("o");
            compare(r.query, "mo");
            compare(names(r.results).split(", ")[0], "Morph Browser");
            keyClick(Qt.Key_Return);
            compare(bench.asked.join(), "application:///morph-browser.desktop");
            compare(r.open, false);
            r.show("");
            compare(names(r.shown), "Morph Browser", "opened lately");
        }
        function test_08_radar_offers_the_web_only_when_it_may() {
            var s = past(start()), r = get(s, "radar");
            r.show("zzz 1");
            keyClick(Qt.Key_Return);
            compare(bench.asked.join(), "https://duckduckgo.com/?q=zzz%201");
            s.change("webSearch", false);
            r.show("zzz");
            keyClick(Qt.Key_Return);
            compare(bench.asked.length, 1);
            keyClick(Qt.Key_Escape);
            compare(r.open, false);
        }
        function test_09_favourites_and_hiding() {
            var s = past(start()), arc = get(s, "arc");
            waitForRendering(s);
            mousePress(arc, arc.width / 2, arc.centreY);
            tryVerify(function () { return s.chosen !== null; }, 3000, "press and hold opens the options");
            mouseRelease(arc, arc.width / 2, arc.centreY);
            compare(s.chosen.name, "Camera");
            compare(bench.asked.length, 0);
            tap(s, "sheet.favourite");
            compare(s.memory.favourites.join(), "lomiri-camera-app");
            s.chosen = null;
            tryCompare(get(s, "sheet"), "visible", false);
            tap(s, "scope.favourites");
            compare(names(s.entries), "Camera");
            tap(s, "scope.all");
            s.chosen = s.apps[1];
            tap(s, "sheet.hide");
            compare(s.entries.length, 5);
            compare(names(s.visibleApps).indexOf("Dekko"), -1);
            get(s, "control").open = true;
            var back = get(s, "control.hidden.dekko.dekkoproject_dekko");
            back.tapped();
            compare(s.entries.length, 6);
        }
        function test_10_ground_control_changes_what_is_on_screen() {
            var s = past(start());
            tap(s, "home.control");
            compare(get(s, "control").open, true);
            tryCompare(get(s, "control"), "x", 0);
            var before = String(s.colours.bottom);
            tap(get(s, "control.view"), "choice.globe");
            compare(get(s, "globe").visible, true);
            compare(get(s, "arc").visible, false);
            get(s, "control.theme").picked("paper");
            verify(String(s.colours.bottom) !== before);
            get(s, "control.reset").tapped();
            compare(s.memory.theme, "night");
            compare(s.memory.onboarded, true);
            tap(s, "control.close");
            compare(get(s, "control").open, false);
        }
        function test_11_settings_are_there_after_a_restart() {
            var s = past(start({ persist: true }));
            s.change("theme", "black"); s.change("size", 1.1);
            s.remember(s.memory);
            s.destroy(); wait(50);
            var again = start({ persist: true });
            compare(again.memory.theme, "black");
            compare(again.memory.size, 1.1);
            compare(again.memory.onboarded, true);
        }
        function test_12_a_phone_that_refuses_says_so() {
            var s = createTemporaryObject(liftoff, bench, { dirs: [{ url: Qt.resolvedUrl("files/not-here").toString(), system: true }] });
            s.change("onboarded", true);
            tryCompare(s, "status", "blocked", 8000);
            verify(get(s, "empty.text").text.indexOf("did not let") > 0);
            compare(get(s, "empty.again").visible, true);
        }
        function test_13_an_app_that_does_not_open_is_named() {
            var s = past(start());
            bench.answers = false;
            s.openApp(s.apps[0]);
            compare(s.toast, "Camera could not be opened");
            compare(s.memory.launches["lomiri-camera-app"], undefined);
        }
        function test_14_everything_fits_a_phone_on_its_side_and_a_tablet_data() { return [{ tag: "phone", w: 360, h: 640 }, { tag: "side", w: 760, h: 360 }, { tag: "tablet", w: 1280, h: 800 }]; }
        function test_14_everything_fits_a_phone_on_its_side_and_a_tablet(d) {
            bench.width = d.w; bench.height = d.h;
            var s = past(start());
            for (var v = 0; v < 2; v++) {
                s.change("view", ["arc", "globe"][v]);
                var view = get(s, s.memory.view);
                verify(view.height > 120, "room for the apps: " + view.height);
                var parts = ["home.control", "home.radar", "scope.all", "clock"];
                for (var i = 0; i < parts.length; i++) {
                    var o = get(s, parts[i]), p = o.mapToItem(s, 0, 0);
                    verify(p.x >= 0 && p.y >= 0 && p.x + o.width <= s.width + 0.5 && p.y + o.height <= s.height + 0.5, parts[i]);
                }
            }
        }
    }
}
