import QtQuick 2.12
import QtQuick.Window 2.12
import Qt.labs.settings 1.0
import "State.js" as St
import "Themes.js" as Themes
import "AppInventory.js" as Inv

// Liftoff for Ubuntu Touch. An app that opens other apps: Lomiri keeps the phone's home screen, so this one opens beside it.
// Plain QtQuick, so the same files run under qmlscene on a desktop; the device's own toolkit is used when it is there (deviceUnit).
Rectangle {
    id: stage
    objectName: "stage"
    width: 400; height: 760
    color: colours.bottom

    readonly property string version: "0.2.0"
    property bool persist: true                       // tests turn it off
    property var dirs: Inv.DIRS                       // tests point it at a folder of their own
    property var opener: function (url) { return Qt.openUrlExternally(url); }
    property var now: function () { return Date.now(); }

    // What is remembered. [memory] is replaced, never changed in place.
    property var memory: St.defaults()
    property var trying: ({})                         // values a slider shows while the finger is down
    readonly property var colours: Themes.colours(memory.theme, memory.accent)
    readonly property real size: trying.size !== undefined ? trying.size : memory.size
    readonly property real curve: trying.curve !== undefined ? trying.curve : memory.curve

    property real unit: 1
    property bool themed: false
    readonly property var apps: inventory.apps
    readonly property var visibleApps: Inv.scoped(apps, { scope: "all", hidden: memory.hidden, favourites: [], launches: {} })
    readonly property var entries: Inv.scoped(apps, memory)
    readonly property alias status: inventory.status
    readonly property var homeView: memory.view === "globe" ? globe : arc
    property string toast: ""

    function remember(next) { memory = next; if (store) store.state = St.encode(next); }
    function change(key, value) { trying = {}; remember(St.set(memory, key, value)); }
    function tryOut(key, value) { var t = {}; t[key] = value; trying = t; }
    function say(text) { toast = text; toastTimer.restart(); }
    function pictureOf(app) { return Inv.iconSource(app, themed); }

    function openApp(app) {
        if (!app) return;
        var url = Inv.launchUrl(app.file);
        if (url === "" || opener(url) === false) { say(app.name + " could not be opened"); return; }
        remember(St.recordLaunch(memory, app.id, now()));
        chosen = null;
        if (radar.open) radar.hide();
    }
    function searchWeb(text) { if (opener(Inv.webUrl(text)) === false) say("No browser answered"); else radar.hide(); }
    property var chosen: null

    // The store is made after the names are set: they decide which file it writes (~/.config/liftoff.mbaliga/, where a click may write).
    property var store: null
    Component { id: storeType; Settings { category: "liftoff"; property string state: "" } }

    // 1 on a desktop; on the phone an eighth of the system's grid unit, so sizes follow the screen and the person's scaling.
    function deviceUnit() {
        var kits = ["Lomiri.Components 1.3", "Ubuntu.Components 1.3"];
        for (var i = 0; i < kits.length; i++) {
            try {
                var probe = Qt.createQmlObject("import QtQuick 2.12\nimport " + kits[i] + "\nQtObject { property real gu: units.gu(1) }", stage, "unit");
                var gu = probe.gu;
                probe.destroy();
                if (gu > 0) { themed = true; return gu / 8; }
            } catch (e) { /* not this one */ }
        }
        return 1;
    }

    Component.onCompleted: {
        Qt.application.name = "liftoff.mbaliga";
        Qt.application.organization = "liftoff.mbaliga";
        unit = deviceUnit();
        if (persist) { store = storeType.createObject(stage); memory = St.decode(store.state); }
        forceActiveFocus();
    }

    Inventory { id: inventory; dirs: stage.dirs }

    // A keyboard, on a desk or a tablet: arrows move, Enter opens, letters search.
    focus: true
    Keys.onPressed: {
        if (firstRun.active || control.open) { if (event.key === Qt.Key_Escape && control.open) { control.closed(); event.accepted = true; } return; }
        if (event.key === Qt.Key_Escape && chosen) chosen = null;
        else if (event.key === Qt.Key_Left || event.key === Qt.Key_Up) homeView.step(-1);
        else if (event.key === Qt.Key_Right || event.key === Qt.Key_Down) homeView.step(1);
        else if (event.key === Qt.Key_Return || event.key === Qt.Key_Enter || event.key === Qt.Key_Space) homeView.openCurrent();
        else if (event.text.length === 1 && event.text > " " && !(event.modifiers & (Qt.ControlModifier | Qt.AltModifier | Qt.MetaModifier))) radar.show(event.text);
        else return;
        event.accepted = true;
    }

    Backdrop { anchors.fill: parent; colours: stage.colours; unit: stage.unit }

    Item {
        id: home
        anchors.fill: parent
        readonly property bool wide: width > height

        Column {
            id: clock
            anchors { top: parent.top; topMargin: (home.wide ? 20 : 56) * stage.unit; left: parent.left; right: parent.right }
            property date time: new Date()
            Timer { interval: 1000; repeat: true; running: Qt.application.state === Qt.ApplicationActive; triggeredOnStart: true; onTriggered: { var t = new Date(); if (Math.floor(t / 60000) !== Math.floor(clock.time / 60000)) clock.time = t; } }
            // Hours and minutes only: the clock turns once a minute, and am or pm would crowd it.
            readonly property string format: stage.memory.clock === "12" ? "h:mm ap" : stage.memory.clock === "24" ? "HH:mm" : Qt.locale().timeFormat(Locale.ShortFormat).replace(/[:.]ss/, "")
            Text {
                objectName: "clock"
                anchors.horizontalCenter: parent.horizontalCenter
                width: parent.width - 48 * stage.unit; horizontalAlignment: Text.AlignHCenter
                fontSizeMode: Text.HorizontalFit; minimumPixelSize: 24 * stage.unit
                text: Qt.formatTime(clock.time, clock.format).replace(/\s?[ap]\.?m\.?\s?/i, "")
                color: stage.colours.ink; font.pixelSize: (home.wide ? 44 : 84) * stage.unit; font.weight: Font.Thin
            }
            Text { anchors.horizontalCenter: parent.horizontalCenter; text: clock.time.toLocaleDateString(Qt.locale(), "dddd d MMMM"); color: stage.colours.dim; font.pixelSize: 17 * stage.unit }
        }

        Item {
            id: field
            anchors { left: parent.left; right: parent.right; top: clock.bottom; bottom: foot.top }
            ArcView {
                id: arc
                objectName: "arc"
                anchors.fill: parent
                visible: stage.memory.view === "arc"
                apps: visible ? stage.entries : []
                colours: stage.colours; unit: stage.unit; size: stage.size; curve: stage.curve; labels: stage.memory.labels
                themed: stage.themed; pictureOf: stage.pictureOf
                onOpened: stage.openApp(app); onHeld: stage.chosen = app
            }
            GlobeView {
                id: globe
                objectName: "globe"
                anchors.fill: parent
                visible: stage.memory.view === "globe"
                apps: visible ? stage.entries : []
                colours: stage.colours; unit: stage.unit; size: stage.size; labels: stage.memory.labels; drift: stage.memory.drift && !radar.open && !control.open
                themed: stage.themed; pictureOf: stage.pictureOf
                onOpened: stage.openApp(app); onHeld: stage.chosen = app
            }
            Column {
                objectName: "empty"
                visible: stage.entries.length === 0
                anchors { left: parent.left; right: parent.right; verticalCenter: parent.verticalCenter; margins: 40 * stage.unit }
                spacing: 12 * stage.unit
                Text {
                    objectName: "empty.text"
                    width: parent.width; wrapMode: Text.WordWrap; horizontalAlignment: Text.AlignHCenter
                    color: stage.colours.ink; font.pixelSize: 20 * stage.unit; font.weight: Font.Light
                    text: stage.status === "looking" ? "Looking for your apps"
                        : stage.status === "blocked" ? "Ubuntu Touch did not let Liftoff read the list of apps on this phone."
                        : stage.memory.scope === "favourites" ? "Hold an app and add it to your favourites."
                        : stage.memory.scope === "recent" ? "Apps you open from here show up in this place."
                        : "Every app is hidden. Show them again in Ground Control."
                }
                TextAction { objectName: "empty.again"; visible: stage.status === "blocked"; width: parent.width; colours: stage.colours; unit: stage.unit; text: "Try again"; onTapped: inventory.rescan() }
            }
        }

        Item {
            id: foot
            anchors { left: parent.left; right: parent.right; bottom: parent.bottom; margins: 16 * stage.unit; bottomMargin: 20 * stage.unit }
            height: 56 * stage.unit
            Glyph { objectName: "home.control"; anchors { left: parent.left; verticalCenter: parent.verticalCenter } name: "dial"; label: "Ground Control"; ink: stage.colours.ink; unit: stage.unit; onTapped: control.open = true }
            Row {
                anchors.centerIn: parent
                spacing: 22 * stage.unit
                Repeater {
                    model: [{ key: "favourites", label: "Favourites" }, { key: "all", label: "All" }, { key: "recent", label: "Recent" }]
                    Item {
                        objectName: "scope." + modelData.key
                        width: scopeWord.implicitWidth; height: 48 * stage.unit
                        Accessible.role: Accessible.PageTab
                        Accessible.name: modelData.label
                        Accessible.onPressAction: stage.change("scope", modelData.key)
                        Text { id: scopeWord; anchors.verticalCenter: parent.verticalCenter; text: modelData.label; font.pixelSize: 16 * stage.unit; color: stage.memory.scope === modelData.key ? stage.colours.accent : stage.colours.dim }
                        MouseArea { anchors.fill: parent; anchors.margins: -8 * stage.unit; onClicked: stage.change("scope", modelData.key) }
                    }
                }
            }
            Glyph { objectName: "home.radar"; anchors { right: parent.right; verticalCenter: parent.verticalCenter } name: "search"; label: "Search"; ink: stage.colours.ink; unit: stage.unit; onTapped: radar.show("") }
        }
    }

    Radar {
        id: radar
        objectName: "radar"
        anchors.fill: parent
        apps: stage.visibleApps; launches: stage.memory.launches; web: stage.memory.webSearch
        colours: stage.colours; unit: stage.unit; themed: stage.themed; pictureOf: stage.pictureOf
        onOpened: stage.openApp(app); onHeld: { hide(); stage.chosen = app; } onWebSearch: stage.searchWeb(text)
        onClosed: stage.forceActiveFocus()
    }
    AppSheet {
        id: sheet
        objectName: "sheet"
        anchors.fill: parent
        app: stage.chosen; memory: stage.memory
        colours: stage.colours; unit: stage.unit; themed: stage.themed; pictureOf: stage.pictureOf
        onOpenApp: stage.openApp(app)
        onToggleFavourite: stage.remember(St.toggleFavourite(stage.memory, id))
        onMove: stage.remember(St.moveFavourite(stage.memory, id, by))
        onHideApp: { stage.remember(St.hide(stage.memory, app.id)); stage.chosen = null; stage.say(app.name + " is hidden. Ground Control shows it again."); }
        onStore: { if (stage.opener(url) === false) stage.say("The OpenStore did not answer"); stage.chosen = null; }
        onClosed: stage.chosen = null
    }
    GroundControl {
        id: control
        objectName: "control"
        memory: { var m = JSON.parse(JSON.stringify(stage.memory)); m.size = stage.size; m.curve = stage.curve; return m; }
        colours: stage.colours; unit: stage.unit; version: stage.version; report: inventory.report; appCount: stage.apps.length
        hiddenApps: stage.apps.filter(function (a) { return stage.memory.hidden.indexOf(a.id) >= 0; })
        onChanged: stage.change(key, value); onPreview: stage.tryOut(key, value)
        onUnhide: stage.remember(St.unhide(stage.memory, id))
        onRescan: { inventory.rescan(); stage.say("Looking for apps"); }
        onReset: { stage.trying = {}; stage.remember(St.reset(stage.memory)); }
        onClosed: { open = false; stage.forceActiveFocus(); }
    }
    Loader {
        id: firstRun
        objectName: "firstRun"
        anchors.fill: parent
        active: !stage.memory.onboarded
        sourceComponent: FirstRun {
            memory: stage.memory; colours: stage.colours; unit: stage.unit
            onChanged: stage.change(key, value)
            onDone: { stage.change("onboarded", true); stage.forceActiveFocus(); }
        }
    }

    Text {
        anchors { horizontalCenter: parent.horizontalCenter; bottom: parent.bottom; bottomMargin: 88 * stage.unit }
        width: parent.width - 48 * stage.unit; horizontalAlignment: Text.AlignHCenter; wrapMode: Text.WordWrap
        text: stage.toast; color: stage.colours.ink; font.pixelSize: 16 * stage.unit
        style: Text.Outline; styleColor: stage.colours.bottom
        opacity: toastTimer.running ? 1 : 0
        Behavior on opacity { NumberAnimation { duration: 180 } }
    }
    Timer { id: toastTimer; interval: 2600 }
}
