import QtQuick 2.12
import QtQuick.Window 2.12
import "AppInventory.js" as Inv

// The one search. Results grow upwards in importance: the first one is large and opens with Enter.
Item {
    id: radar
    property var apps: []
    property var launches: ({})
    property var colours
    property real unit: 1
    property bool themed: false
    property bool web: true
    property bool open: false
    property alias query: field.text
    property var pictureOf: function (app) { return ""; }
    readonly property var results: Inv.search(apps, query, launches)
    readonly property var latest: Inv.scoped(apps, { scope: "recent", hidden: [], favourites: [], launches: launches }).slice(0, 8)
    readonly property var shown: query.trim() === "" ? latest : results

    signal opened(var app)
    signal held(var app)
    signal webSearch(string text)
    signal closed()

    function show(text) { query = text || ""; open = true; field.forceActiveFocus(); field.cursorPosition = query.length; Qt.inputMethod.show(); }
    function hide() { open = false; field.focus = false; Qt.inputMethod.hide(); query = ""; closed(); }
    function enter() { if (query.trim() === "") return; if (results.length > 0) opened(results[0]); else if (web) webSearch(query); }

    visible: opacity > 0
    opacity: open ? 1 : 0
    Behavior on opacity { NumberAnimation { duration: 160 } }

    MouseArea { anchors.fill: parent; onClicked: radar.hide() }   // nothing behind reacts; empty space closes
    Rectangle { anchors.fill: parent; color: radar.colours.bottom; opacity: 0.9 }

    Item {
        id: top
        anchors { left: parent.left; right: parent.right; top: parent.top; margins: 16 * radar.unit; topMargin: 12 * radar.unit }
        height: 64 * radar.unit
        TextInput {
            id: field
            objectName: "radar.field"
            anchors { left: parent.left; right: shut.left; verticalCenter: parent.verticalCenter; leftMargin: 8 * radar.unit }
            color: radar.colours.ink; selectionColor: radar.colours.accent
            font.pixelSize: 30 * radar.unit; font.weight: Font.Light
            clip: true
            inputMethodHints: Qt.ImhNoPredictiveText | Qt.ImhNoAutoUppercase
            enabled: radar.open
            Keys.onEscapePressed: radar.hide()
            // Taken here and not from onAccepted: an Enter that goes on from here would also open the app at the front of the home.
            Keys.onReturnPressed: { Qt.inputMethod.commit(); radar.enter(); }
            Keys.onEnterPressed: { Qt.inputMethod.commit(); radar.enter(); }
            Text { visible: field.text === "" && field.preeditText === ""; text: "Search"; color: radar.colours.dim; font: field.font }
        }
        Glyph { id: shut; objectName: "radar.close"; anchors { right: parent.right; verticalCenter: parent.verticalCenter } name: "close"; label: "Close search"; ink: radar.colours.ink; unit: radar.unit; onTapped: radar.hide() }
    }
    ListView {
        id: list
        anchors { left: parent.left; right: parent.right; top: top.bottom; bottom: parent.bottom; leftMargin: 24 * radar.unit; rightMargin: 24 * radar.unit }
        anchors.bottomMargin: Math.max(0, Qt.inputMethod.keyboardRectangle.height / Math.max(1, Screen.devicePixelRatio))
        clip: true
        model: radar.shown.length
        header: Text {
            visible: radar.query.trim() === "" && radar.shown.length > 0
            height: visible ? 40 * radar.unit : 0
            text: "Opened lately"; color: radar.colours.dim; font.pixelSize: 14 * radar.unit; verticalAlignment: Text.AlignVCenter
        }
        delegate: Item {
            readonly property var app: radar.shown[index] || null
            readonly property bool first: index === 0 && radar.query.trim() !== ""
            objectName: "radar.row" + index
            width: list.width; height: (first ? 104 : 64) * radar.unit
            Accessible.role: Accessible.Button
            Accessible.name: app ? app.name : ""
            Accessible.onPressAction: radar.opened(app)
            AppIcon { id: face; anchors.verticalCenter: parent.verticalCenter; width: (parent.first ? 76 : 44) * radar.unit; height: width; app: parent.app; themed: radar.themed; picture: parent.app ? radar.pictureOf(parent.app) : "" }
            Text {
                anchors { left: face.right; leftMargin: 18 * radar.unit; right: parent.right; verticalCenter: parent.verticalCenter }
                text: parent.app ? parent.app.name : ""; elide: Text.ElideRight
                color: radar.colours.ink; font.pixelSize: (parent.first ? 28 : 19) * radar.unit; font.weight: Font.Light
            }
            MouseArea { anchors.fill: parent; onClicked: radar.opened(parent.app); onPressAndHold: radar.held(parent.app) }
        }
        footer: Item {
            visible: radar.web && radar.query.trim() !== ""
            width: list.width; height: visible ? 72 * radar.unit : 0
            Text {
                objectName: "radar.web"
                anchors { left: parent.left; right: parent.right; verticalCenter: parent.verticalCenter }
                text: "Search the web for “" + radar.query.trim() + "”"; elide: Text.ElideRight
                color: radar.colours.accent; font.pixelSize: 17 * radar.unit
            }
            MouseArea { anchors.fill: parent; onClicked: radar.webSearch(radar.query) }
        }
    }
    Text {
        anchors { top: top.bottom; topMargin: 24 * radar.unit; left: parent.left; right: parent.right; margins: 24 * radar.unit }
        visible: radar.query.trim() !== "" && radar.results.length === 0 && !radar.web
        text: "No app by that name"; color: radar.colours.dim; font.pixelSize: 17 * radar.unit
    }
}
