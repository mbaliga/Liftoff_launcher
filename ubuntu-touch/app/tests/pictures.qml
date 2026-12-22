import QtQuick 2.12
import QtTest 1.12
import "../qml"

// Not a test: saves pictures of the main screens into the current folder, to look at.
// xvfb-run qmltestrunner -input ubuntu-touch/app/tests/pictures.qml
Item {
    id: bench
    width: 400; height: 760
    property var many: ["Camera", "Clock", "Calendar", "Contacts", "Dekko", "Files", "Gallery", "Maps", "Messages", "Morph Browser", "Music", "Notes", "Phone", "Podbird", "System Settings", "TELEports", "Terminal", "Weather", "Writer", "uNav"]
    Main { id: s; anchors.fill: parent; persist: false; dirs: [{ url: Qt.resolvedUrl("files/system").toString(), system: true }] }
    TestCase {
        name: "Pictures"; when: windowShown
        function shot(name) { wait(700); grabImage(s).save(name + ".png"); }
        function test_pictures() {
            tryCompare(s, "status", "ready", 8000);
            shot("1-first");
            findChild(s, "first.next").tapped(); shot("2-first-shape");
            s.change("onboarded", true);
            var inv = null;
            for (var i = 0; i < s.data.length; i++) if (s.data[i].report !== undefined && s.data[i].rescan) inv = s.data[i];
            inv.apps = bench.many.map(function (n) { return { id: n, file: n + ".desktop", name: n, icon: "", path: "", keywords: "", system: true }; });
            findChild(s, "arc").pos = 6; shot("3-arc");
            s.change("view", "globe"); shot("4-globe");
            findChild(s, "radar").show("m"); shot("5-radar"); findChild(s, "radar").hide();
            s.chosen = s.apps[4]; shot("6-sheet"); s.chosen = null;
            findChild(s, "control").open = true; shot("7-control");
            s.change("theme", "paper"); findChild(s, "control").open = false; shot("8-paper-globe");
            bench.width = 1000; bench.height = 600; s.change("view", "arc"); s.change("theme", "black"); findChild(s, "arc").pos = 9; shot("9-wide-arc");
        }
    }
}
