import QtQuick 2.12

// The few line glyphs Liftoff needs, drawn so they follow the theme's ink. [name]: search, dial, close, star, up, down.
Item {
    id: glyph
    property string name: ""
    property color ink: "white"
    property bool filled: false
    property real unit: 1
    property string label: ""
    signal tapped()

    width: 48 * unit; height: width
    Accessible.role: Accessible.Button
    Accessible.name: label
    Accessible.onPressAction: tapped()

    Canvas {
        id: pen
        anchors.centerIn: parent
        width: 24 * glyph.unit; height: width
        opacity: area.pressed ? 0.5 : 1
        property string what: glyph.name + glyph.ink + glyph.filled + width
        onWhatChanged: requestPaint()
        onPaint: {
            var c = getContext("2d"), u = width / 24;
            c.reset(); c.scale(u, u);
            c.strokeStyle = String(glyph.ink); c.fillStyle = String(glyph.ink); c.lineWidth = 1.7; c.lineCap = "round"; c.lineJoin = "round";
            c.beginPath();
            if (glyph.name === "search") { c.arc(10.5, 10.5, 6.5, 0, 2 * Math.PI); c.moveTo(15.4, 15.4); c.lineTo(20.5, 20.5); }
            else if (glyph.name === "close") { c.moveTo(5, 5); c.lineTo(19, 19); c.moveTo(19, 5); c.lineTo(5, 19); }
            else if (glyph.name === "up") { c.moveTo(6, 15); c.lineTo(12, 9); c.lineTo(18, 15); }
            else if (glyph.name === "down") { c.moveTo(6, 9); c.lineTo(12, 15); c.lineTo(18, 9); }
            else if (glyph.name === "dial") {
                c.arc(12, 12, 8.5, Math.PI * 0.75, Math.PI * 2.25); c.moveTo(12, 12); c.lineTo(16.6, 7.6);
            } else if (glyph.name === "star") {
                for (var i = 0; i < 10; i++) {
                    var r = i % 2 ? 3.9 : 9, a = -Math.PI / 2 + i * Math.PI / 5;
                    if (i === 0) c.moveTo(12 + r * Math.cos(a), 12.6 + r * Math.sin(a)); else c.lineTo(12 + r * Math.cos(a), 12.6 + r * Math.sin(a));
                }
                c.closePath();
                if (glyph.filled) c.fill();
            }
            c.stroke();
        }
    }
    MouseArea { id: area; anchors.fill: parent; onClicked: glyph.tapped() }
}
