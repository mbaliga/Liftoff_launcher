import QtQuick 2.12
import Qt.labs.folderlistmodel 2.12
import "AppInventory.js" as Inv

// Reads the installed apps from the .desktop files Lomiri itself uses. Nothing is shown here: [apps] is the list, [status] says how it
// went. A folder that is missing or refused is skipped after a moment; when no folder gives a single app the status is "blocked".
Item {
    id: inventory

    property var dirs: Inv.DIRS          // replaced in tests
    property string locale: Qt.locale().name
    property string status: "looking"    // looking, ready, blocked
    property var apps: []
    property var report: []              // one line per folder, for the About page

    property int step: -1
    property var found: []
    property int waiting: 0

    function rescan() { found = []; report = []; step = -1; if (apps.length === 0) status = "looking"; advance(); }
    Component.onCompleted: rescan()

    function advance() {
        patience.stop();
        if (step + 1 >= dirs.length) {
            var merged = Inv.merge(found);
            if (merged.length > 0) { apps = merged; status = "ready"; } else if (apps.length === 0) status = "blocked";
            step = dirs.length;
            return;
        }
        step++;
        folders.folder = "";
        folders.folder = dirs[step].url;
        patience.restart();
    }
    function said(text) { report = report.concat([dirs[step].url.replace("file://", "") + ": " + text]); }

    function read() {
        var here = step, n = folders.count, system = dirs[step].system;
        patience.stop();
        if (n === 0) { said("nothing readable"); advance(); return; }
        waiting = n;
        var kept = 0;
        for (var i = 0; i < n; i++) (function (url, name) {
            var x = new XMLHttpRequest();
            x.onreadystatechange = function () {
                if (x.readyState !== XMLHttpRequest.DONE || here !== inventory.step) return;
                var e = x.responseText ? Inv.entry(name, x.responseText, system, inventory.locale) : null;
                if (e) { kept++; inventory.found.push(e); }
                if (--inventory.waiting === 0) { inventory.said(n + " files, " + kept + " apps"); inventory.advance(); }
            };
            try { x.open("GET", url); x.send(); } catch (err) { if (--inventory.waiting === 0) { inventory.said("reading refused"); inventory.advance(); } }
        })(folders.get(i, "fileURL").toString(), folders.get(i, "fileName"));
    }

    FolderListModel {
        id: folders
        nameFilters: ["*.desktop"]
        showDirs: false
        onStatusChanged: if (status === FolderListModel.Ready && inventory.step >= 0 && inventory.step < inventory.dirs.length
                             && folder.toString() === inventory.dirs[inventory.step].url) settle.restart()
    }
    // The model says Ready before its rows are in; one turn of the event loop later they are.
    Timer { id: settle; interval: 30; onTriggered: inventory.read() }
    Timer { id: patience; interval: 2500; onTriggered: { inventory.said("no answer"); inventory.advance(); } }

    // Installing or removing an app happens in another app, so look again on the way back.
    Connections {
        target: Qt.application
        // The older spelling on purpose: Ubuntu Touch 20.04 has Qt 5.12, which does not know the function form.
        onStateChanged: if (Qt.application.state === Qt.ApplicationActive && inventory.step >= inventory.dirs.length) inventory.rescan()
    }
}
