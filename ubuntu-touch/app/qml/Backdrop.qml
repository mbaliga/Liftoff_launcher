import QtQuick 2.12

// The space behind everything: a slow gradient, a glow on the horizon where the apps are, and a dot grid that fades out from it.
Item {
    id: backdrop
    property var colours
    property real unit: 1
    Rectangle {
        anchors.fill: parent
        gradient: Gradient {
            GradientStop { position: 0; color: backdrop.colours.top }
            GradientStop { position: 1; color: backdrop.colours.bottom }
        }
    }
    Canvas {
        id: canvas
        anchors.fill: parent
        property var colours: backdrop.colours
        onColoursChanged: requestPaint()
        onPaint: {
            var c = getContext("2d"), w = width, h = height, cx = w / 2, cy = h * 0.52, r = Math.max(w, h) * 0.62;
            c.reset();
            c.save();
            c.translate(cx, cy); c.scale(1, 0.62);
            var g = c.createRadialGradient(0, 0, 0, 0, 0, r);
            g.addColorStop(0, String(colours.horizon)); g.addColorStop(1, "rgba(0,0,0,0)");
            c.globalAlpha = 0.55; c.fillStyle = g; c.fillRect(-r, -r, 2 * r, 2 * r);
            c.restore();
            var step = 24 * backdrop.unit;
            c.fillStyle = String(colours.dot);
            for (var y = (h % step) / 2; y < h; y += step)
                for (var x = (w % step) / 2; x < w; x += step) {
                    var dx = (x - cx) / (w * 0.62), dy = (y - cy) / (h * 0.5), a = 1 - Math.sqrt(dx * dx + dy * dy);
                    if (a <= 0) continue;
                    c.globalAlpha = 0.16 * a; c.beginPath(); c.arc(x, y, 1.1 * backdrop.unit, 0, 2 * Math.PI); c.fill();
                }
        }
    }
}
