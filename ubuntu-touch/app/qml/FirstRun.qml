import QtQuick 2.12

// Shown once, on a fresh install: what Liftoff is here, how the home looks, how to keep it at hand.
Item {
    id: first
    property var memory
    property var colours
    property real unit: 1
    property int step: 0
    signal changed(string key, var value)
    signal done()

    MouseArea { anchors.fill: parent }
    Backdrop { anchors.fill: parent; colours: first.colours; unit: first.unit }

    Column {
        anchors { left: parent.left; right: parent.right; verticalCenter: parent.verticalCenter; margins: 32 * first.unit }
        spacing: 18 * first.unit
        Text {
            objectName: "first.title"
            width: parent.width; wrapMode: Text.WordWrap
            text: ["Your apps, on an arc or a globe", "Pick a home", "Keep it one swipe away"][first.step]
            color: first.colours.ink; font.pixelSize: 36 * first.unit; font.weight: Font.Light
        }
        Text {
            width: parent.width; wrapMode: Text.WordWrap; lineHeight: 1.3
            visible: first.step !== 1
            text: first.step === 0 ? "Drag to look through them, tap to open, hold one for more. Start typing to search."
                                   : "Ubuntu Touch keeps its own home screen, and Liftoff opens beside it. Swipe in from the left edge, hold Liftoff's icon and pin it there."
            color: first.colours.dim; font.pixelSize: 18 * first.unit
        }
        Choice { objectName: "first.view"; visible: first.step === 1; width: parent.width; colours: first.colours; unit: first.unit; title: "Shape"; value: first.memory.view; options: [{ key: "arc", label: "Arc" }, { key: "globe", label: "Globe" }]; onPicked: first.changed("view", key) }
        Choice { objectName: "first.theme"; visible: first.step === 1; width: parent.width; colours: first.colours; unit: first.unit; title: "Theme"; value: first.memory.theme; options: [{ key: "night", label: "Night" }, { key: "black", label: "Black" }, { key: "paper", label: "Paper" }]; onPicked: first.changed("theme", key) }
        Item { width: 1; height: 12 * first.unit }
        TextAction { objectName: "first.next"; strong: true; colours: first.colours; unit: first.unit; text: first.step < 2 ? "Next" : "Open Liftoff"; onTapped: if (first.step < 2) first.step++; else first.done() }
        TextAction { objectName: "first.skip"; visible: first.step < 2; colours: first.colours; unit: first.unit; text: "Skip"; onTapped: first.done() }
    }
}
