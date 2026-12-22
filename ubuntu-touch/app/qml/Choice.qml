import QtQuick 2.12

// A setting with a few named values: words with space between them, the chosen one in the accent colour with a short mark under it.
Column {
    id: choice
    property string title: ""
    property var options: []      // [{ key, label }]
    property string value: ""
    property var colours
    property real unit: 1
    signal picked(string key)
    spacing: 2 * unit

    Text { visible: choice.title !== ""; text: choice.title; color: choice.colours.dim; font.pixelSize: 14 * choice.unit }
    Flow {
        width: choice.width
        spacing: 24 * choice.unit
        Repeater {
            model: choice.options
            Item {
                objectName: "choice." + modelData.key
                width: Math.max(word.implicitWidth, 32 * choice.unit); height: 48 * choice.unit
                Accessible.role: Accessible.RadioButton
                Accessible.name: choice.title + ", " + modelData.label
                Accessible.checked: modelData.key === choice.value
                Accessible.onPressAction: choice.picked(modelData.key)
                Text {
                    id: word
                    anchors.verticalCenter: parent.verticalCenter
                    text: modelData.label
                    color: modelData.key === choice.value ? choice.colours.accent : choice.colours.ink
                    font.pixelSize: 19 * choice.unit; font.weight: Font.Light
                }
                Rectangle {
                    visible: modelData.key === choice.value
                    anchors { left: word.left; top: word.bottom; topMargin: 3 * choice.unit }
                    width: 18 * choice.unit; height: 2 * choice.unit; radius: height / 2; color: choice.colours.accent
                }
                MouseArea { anchors.fill: parent; anchors.margins: -6 * choice.unit; onClicked: choice.picked(modelData.key) }
            }
        }
    }
}
