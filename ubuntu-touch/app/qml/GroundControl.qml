import QtQuick 2.12
import QtQuick.Window 2.12

// Settings. Everything applies at once and is remembered.
Item {
    id: control
    property var memory
    property var colours
    property real unit: 1
    property bool open: false
    property var hiddenApps: []        // the installed apps that are hidden, for the list at the end
    property int appCount: 0
    property var report: []
    property string version: ""

    signal changed(string key, var value)
    signal preview(string key, var value)
    signal unhide(string id)
    signal rescan()
    signal reset()
    signal closed()

    property real away: open ? 0 : 1   // a share of the width, so that turning the phone or starting up moves nothing
    Behavior on away { NumberAnimation { duration: 240; easing.type: Easing.OutCubic } }
    visible: away < 1
    width: parent ? parent.width : 0; height: parent ? parent.height : 0
    x: away * width

    MouseArea { anchors.fill: parent }
    Backdrop { anchors.fill: parent; colours: control.colours; unit: control.unit }

    Flickable {
        id: page
        objectName: "control.page"
        anchors.fill: parent
        contentHeight: list.height + 48 * control.unit
        boundsBehavior: Flickable.DragOverBounds
        Column {
            id: list
            width: Math.min(page.width, 560 * control.unit) - 48 * control.unit
            x: (page.width - width) / 2
            spacing: 14 * control.unit

            Item {
                width: parent.width; height: 96 * control.unit
                Text { anchors { left: parent.left; bottom: parent.bottom; bottomMargin: 8 * control.unit } text: "Ground Control"; color: control.colours.ink; font.pixelSize: 34 * control.unit; font.weight: Font.Light }
                Glyph { objectName: "control.close"; anchors { right: parent.right; bottom: parent.bottom } name: "close"; label: "Close Ground Control"; ink: control.colours.ink; unit: control.unit; onTapped: control.closed() }
            }
            Choice { objectName: "control.view"; width: parent.width; title: "Home"; colours: control.colours; unit: control.unit; value: control.memory.view; options: [{ key: "arc", label: "Arc" }, { key: "globe", label: "Globe" }]; onPicked: control.changed("view", key) }
            Range { objectName: "control.curve"; width: parent.width; visible: control.memory.view === "arc"; title: "Curve of the arc"; colours: control.colours; unit: control.unit; value: control.memory.curve; onMoved: control.preview("curve", v); onSettled: control.changed("curve", v) }
            Range { objectName: "control.size"; width: parent.width; title: "Icon size"; from: 0.75; to: 1.35; colours: control.colours; unit: control.unit; value: control.memory.size; onMoved: control.preview("size", v); onSettled: control.changed("size", v) }
            Choice { objectName: "control.labels"; width: parent.width; title: "Name of the app in front"; colours: control.colours; unit: control.unit; value: control.memory.labels ? "on" : "off"; options: [{ key: "on", label: "Shown" }, { key: "off", label: "Not shown" }]; onPicked: control.changed("labels", key === "on") }
            Choice { objectName: "control.drift"; width: parent.width; visible: control.memory.view === "globe"; title: "Globe left alone"; colours: control.colours; unit: control.unit; value: control.memory.drift ? "on" : "off"; options: [{ key: "on", label: "Drifts" }, { key: "off", label: "Keeps still" }]; onPicked: control.changed("drift", key === "on") }
            Choice { objectName: "control.clock"; width: parent.width; title: "Clock"; colours: control.colours; unit: control.unit; value: control.memory.clock; options: [{ key: "system", label: "Like the phone" }, { key: "12", label: "12-hour" }, { key: "24", label: "24-hour" }]; onPicked: control.changed("clock", key) }

            Item { width: 1; height: 12 * control.unit }
            Choice { objectName: "control.theme"; width: parent.width; title: "Theme"; colours: control.colours; unit: control.unit; value: control.memory.theme; options: [{ key: "night", label: "Night" }, { key: "black", label: "Black" }, { key: "paper", label: "Paper" }]; onPicked: control.changed("theme", key) }
            Choice { objectName: "control.accent"; width: parent.width; title: "Accent"; colours: control.colours; unit: control.unit; value: control.memory.accent; options: [{ key: "violet", label: "Violet" }, { key: "lime", label: "Lime" }, { key: "cyan", label: "Cyan" }, { key: "coral", label: "Coral" }]; onPicked: control.changed("accent", key) }

            Item { width: 1; height: 12 * control.unit }
            Choice { objectName: "control.web"; width: parent.width; title: "Radar offers a web search"; colours: control.colours; unit: control.unit; value: control.memory.webSearch ? "on" : "off"; options: [{ key: "on", label: "Yes" }, { key: "off", label: "No" }]; onPicked: control.changed("webSearch", key === "on") }

            Item { width: 1; height: 12 * control.unit; visible: control.hiddenApps.length > 0 }
            Text { visible: control.hiddenApps.length > 0; text: "Hidden apps, tap to show again"; color: control.colours.dim; font.pixelSize: 14 * control.unit }
            Repeater {
                model: control.hiddenApps
                TextAction { objectName: "control.hidden." + modelData.id; colours: control.colours; unit: control.unit; text: modelData.name; onTapped: control.unhide(modelData.id) }
            }

            Item { width: 1; height: 12 * control.unit }
            TextAction { objectName: "control.rescan"; colours: control.colours; unit: control.unit; text: "Look for apps again"; note: control.appCount + (control.appCount === 1 ? " app found" : " apps found"); onTapped: control.rescan() }
            TextAction { objectName: "control.reset"; colours: control.colours; unit: control.unit; text: "Settings back to how they came"; note: "Favourites and hidden apps stay"; onTapped: control.reset() }
            Text { width: parent.width; topPadding: 12 * control.unit; wrapMode: Text.WordWrap; color: control.colours.dim; font.pixelSize: 13 * control.unit; lineHeight: 1.3; text: "Liftoff " + control.version + "\n" + control.report.join("\n") }
        }
    }
}
