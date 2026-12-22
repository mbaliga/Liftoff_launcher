import QtQuick 2.12

// A setting on a scale. The value follows the finger; it is stored when the finger lifts.
Column {
    id: range
    property string title: ""
    property real from: 0
    property real to: 1
    property real value: 0
    property var colours
    property real unit: 1
    signal moved(real v)
    signal settled(real v)
    spacing: 0

    Text { text: range.title; color: range.colours.dim; font.pixelSize: 14 * range.unit }
    Item {
        width: range.width; height: 48 * range.unit
        readonly property real part: Math.max(0, Math.min(1, (range.value - range.from) / (range.to - range.from)))
        id: track
        Accessible.role: Accessible.Slider
        Accessible.name: range.title
        Rectangle { anchors.verticalCenter: parent.verticalCenter; width: parent.width; height: 2 * range.unit; radius: height / 2; color: range.colours.ink; opacity: 0.18 }
        Rectangle { anchors.verticalCenter: parent.verticalCenter; width: parent.width * track.part; height: 2 * range.unit; radius: height / 2; color: range.colours.accent }
        Rectangle {
            anchors.verticalCenter: parent.verticalCenter
            x: (parent.width - width) * track.part
            width: (hand.pressed ? 26 : 20) * range.unit; height: width; radius: width / 2; color: range.colours.accent
            Behavior on width { NumberAnimation { duration: 90 } }
        }
        MouseArea {
            id: hand
            anchors.fill: parent
            preventStealing: true
            function at(x) { return range.from + Math.max(0, Math.min(1, x / width)) * (range.to - range.from); }
            onPressed: range.moved(at(mouse.x))
            onPositionChanged: range.moved(at(mouse.x))
            onReleased: range.settled(at(mouse.x))
        }
    }
}
