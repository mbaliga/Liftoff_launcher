import QtQuick 2.12
import "AppInventory.js" as Inv

// What can be done with one app: opened by a long press.
Item {
    id: sheet
    property var app: null
    property var memory
    property var colours
    property real unit: 1
    property bool themed: false
    property var pictureOf: function (app) { return ""; }
    readonly property bool favourite: app !== null && memory.favourites.indexOf(app.id) >= 0
    readonly property int place: app !== null ? memory.favourites.indexOf(app.id) : -1

    signal openApp(var app)
    signal toggleFavourite(string id)
    signal move(string id, int by)
    signal hideApp(var app)
    signal store(string url)
    signal closed()

    visible: opacity > 0
    opacity: app ? 1 : 0
    Behavior on opacity { NumberAnimation { duration: 140 } }
    MouseArea { anchors.fill: parent; onClicked: sheet.closed() }
    Rectangle { anchors.fill: parent; color: sheet.colours.bottom; opacity: 0.92 }

    Column {
        anchors { left: parent.left; right: parent.right; verticalCenter: parent.verticalCenter; margins: 32 * sheet.unit }
        spacing: 4 * sheet.unit
        AppIcon { width: 104 * sheet.unit; height: width; app: sheet.app; themed: sheet.themed; picture: sheet.app ? sheet.pictureOf(sheet.app) : "" }
        Text { width: parent.width; text: sheet.app ? sheet.app.name : ""; elide: Text.ElideRight; color: sheet.colours.ink; font.pixelSize: 32 * sheet.unit; font.weight: Font.Light; bottomPadding: 12 * sheet.unit; topPadding: 12 * sheet.unit }
        TextAction { colours: sheet.colours; unit: sheet.unit; objectName: "sheet.open"; text: "Open"; onTapped: sheet.openApp(sheet.app) }
        TextAction { colours: sheet.colours; unit: sheet.unit; objectName: "sheet.favourite"; text: sheet.favourite ? "Remove from favourites" : "Add to favourites"; onTapped: sheet.toggleFavourite(sheet.app.id) }
        TextAction { colours: sheet.colours; unit: sheet.unit; objectName: "sheet.earlier"; visible: sheet.place > 0; text: "Move earlier in favourites"; onTapped: sheet.move(sheet.app.id, -1) }
        TextAction { colours: sheet.colours; unit: sheet.unit; objectName: "sheet.later"; visible: sheet.place >= 0 && sheet.place < sheet.memory.favourites.length - 1; text: "Move later in favourites"; onTapped: sheet.move(sheet.app.id, 1) }
        TextAction { colours: sheet.colours; unit: sheet.unit; objectName: "sheet.store"; visible: sheet.app !== null && Inv.storeUrl(sheet.app.file) !== ""; text: "Show in the OpenStore"; onTapped: sheet.store(Inv.storeUrl(sheet.app.file)) }
        TextAction { colours: sheet.colours; unit: sheet.unit; objectName: "sheet.hide"; text: "Hide in Liftoff"; onTapped: sheet.hideApp(sheet.app) }
    }
}
