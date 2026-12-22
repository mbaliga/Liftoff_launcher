import QtQuick 2.12

// A line of text that does something. 48 units high, no box.
Item {
    id: action
    property string text: ""
    property string note: ""
    property bool strong: false
    property var colours
    property real unit: 1
    signal tapped()
    width: parent ? parent.width : 0
    height: visible ? Math.max(48 * unit, words.implicitHeight + 16 * unit) : 0
    Accessible.role: Accessible.Button
    Accessible.name: text + (note !== "" ? ", " + note : "")
    Accessible.onPressAction: tapped()
    Column {
        id: words
        width: parent.width
        anchors.verticalCenter: parent.verticalCenter
        opacity: area.pressed ? 0.5 : 1
        Text { width: parent.width; text: action.text; wrapMode: Text.WordWrap; color: action.strong ? action.colours.accent : action.colours.ink; font.pixelSize: (action.strong ? 24 : 19) * action.unit; font.weight: Font.Light }
        Text { width: parent.width; visible: action.note !== ""; text: action.note; wrapMode: Text.WordWrap; color: action.colours.dim; font.pixelSize: 14 * action.unit }
    }
    MouseArea { id: area; anchors.fill: parent; onClicked: action.tapped() }
}
