import QtQuick 2.12
import "SphereMath.js" as SM

// Every app on a globe: drag to turn it, tap one near the front to open it, press and hold for its options. Left alone it drifts slowly.
Item {
    id: globe
    property var apps: []
    property var colours
    property real unit: 1
    property real size: 1
    property bool labels: true
    property bool drift: true
    property bool themed: false
    property var pictureOf: function (app) { return ""; }
    property real yaw: 0
    property real pitch: 0
    readonly property int count: apps.length
    readonly property var points: SM.globeItems(count)
    readonly property real w: width
    // The projection keeps the centre at 46 percent of its height; the globe sits a little higher than the middle.
    readonly property real h: height * 0.95
    readonly property real side: size * Math.min(width, height) * (count > 60 ? 0.13 : count > 30 ? 0.15 : 0.18)
    readonly property int current: nearest()
    readonly property var currentApp: count > 0 ? apps[current] : null

    signal opened(var app)
    signal held(var app)

    function at(i) { return SM.globeProject(points[i], yaw, pitch, w, h, 1); }
    function nearest() {
        var best = 0, z = -2;
        for (var i = 0; i < points.length; i++) { var p = at(i); if (p.pz > z) { z = p.pz; best = i; } }
        return best;
    }
    function itemAt(x, y) {
        var best = -1, z = -2;
        for (var i = 0; i < points.length; i++) {
            var p = at(i);
            if (p.op > 0.35 && Math.abs(x - p.sx) <= side * p.sc / 2 && Math.abs(y - p.sy) <= side * p.sc / 2 && p.pz > z) { z = p.pz; best = i; }
        }
        return best;
    }
    // Turns the globe the short way round until app i is at the front.
    function go(i) {
        if (i < 0 || i >= count) return;
        var f = SM.facing(points[i]), turn = f.yaw - yaw;
        turn = turn - 2 * Math.PI * Math.round(turn / (2 * Math.PI));
        spin.stop(); fling.stop(); yawTo.to = yaw + turn; pitchTo.to = f.pitch; spin.start();
    }
    function step(by) { if (count > 0) go((current + by + count) % count); }
    function openCurrent() { if (currentApp) opened(currentApp); }

    ParallelAnimation {
        id: spin
        NumberAnimation { id: yawTo; target: globe; property: "yaw"; duration: 420; easing.type: Easing.OutCubic }
        NumberAnimation { id: pitchTo; target: globe; property: "pitch"; duration: 420; easing.type: Easing.OutCubic }
    }
    property real vYaw: 0
    property real vPitch: 0
    Timer {
        id: fling
        interval: 16; repeat: true
        onTriggered: {
            globe.yaw += globe.vYaw; globe.pitch = Math.max(-1.4, Math.min(1.4, globe.pitch + globe.vPitch));
            globe.vYaw *= 0.95; globe.vPitch *= 0.95;
            if (Math.abs(globe.vYaw) + Math.abs(globe.vPitch) < 0.0008) stop();
        }
    }
    Timer {
        interval: 33; repeat: true
        running: globe.drift && globe.visible && Qt.application.state === Qt.ApplicationActive && !touch.pressed && !fling.running && !spin.running && globe.count > 1
        onTriggered: globe.yaw += 0.0011
    }

    Repeater {
        model: globe.count
        delegate: Item {
            id: spot
            objectName: "point" + index
            readonly property var app: globe.apps[index] || null
            // The number of apps can change a moment before their places do.
            readonly property var p: index < globe.points.length ? SM.globeProject(globe.points[index], globe.yaw, globe.pitch, globe.w, globe.h, 1) : ({ sx: 0, sy: 0, pz: -1, sc: 1, op: 0, visible: false })
            visible: p.visible
            width: globe.side; height: width
            x: p.sx - width / 2; y: p.sy - height / 2; z: p.pz; scale: p.sc; opacity: p.op
            Loader {
                anchors.fill: parent
                active: spot.visible || status === Loader.Ready
                sourceComponent: AppIcon { app: spot.app; themed: globe.themed; picture: spot.app ? globe.pictureOf(spot.app) : "" }
            }
        }
    }
    Text {
        visible: globe.labels && globe.currentApp !== null
        anchors { horizontalCenter: parent.horizontalCenter; bottom: parent.bottom; bottomMargin: 8 * globe.unit }
        width: globe.width - 48 * globe.unit; horizontalAlignment: Text.AlignHCenter; elide: Text.ElideRight
        text: globe.currentApp ? globe.currentApp.name : ""
        color: globe.colours.ink; font.pixelSize: 22 * globe.unit; font.weight: Font.Light
    }
    MouseArea {
        id: touch
        anchors.fill: parent
        property real lastX: 0; property real lastY: 0; property real lastT: 0; property real moved: 0; property bool handled: false
        onPressed: { spin.stop(); fling.stop(); globe.vYaw = 0; globe.vPitch = 0; lastX = mouse.x; lastY = mouse.y; lastT = Date.now(); moved = 0; handled = false; }
        onPositionChanged: {
            var r = Math.max(1, Math.min(globe.width * 0.32, globe.height * 0.42)), dx = (mouse.x - lastX) / r, dy = (mouse.y - lastY) / r, now = Date.now();
            moved += Math.abs(mouse.x - lastX) + Math.abs(mouse.y - lastY);
            globe.yaw += dx; globe.pitch = Math.max(-1.4, Math.min(1.4, globe.pitch + dy));
            var t = Math.max(1, now - lastT) / 16;
            globe.vYaw = 0.6 * globe.vYaw + 0.4 * dx / t; globe.vPitch = 0.6 * globe.vPitch + 0.4 * dy / t;
            lastX = mouse.x; lastY = mouse.y; lastT = now;
        }
        onReleased: {
            if (handled) return;
            if (moved < 8 * globe.unit) {
                var i = globe.itemAt(mouse.x, mouse.y);
                if (i >= 0 && globe.at(i).pz > 0.45) globe.opened(globe.apps[i]); else if (i >= 0) globe.go(i);
            } else if (Date.now() - lastT < 90) fling.start();
        }
        onPressAndHold: {
            if (moved >= 8 * globe.unit) return;
            var i = globe.itemAt(mouse.x, mouse.y);
            if (i >= 0) { handled = true; globe.go(i); globe.held(globe.apps[i]); }
        }
        onWheel: globe.step(wheel.angleDelta.y > 0 || wheel.angleDelta.x > 0 ? -1 : 1)
    }
}
