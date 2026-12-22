import QtQuick 2.12
import "SphereMath.js" as SM

// The apps on an arc, the one at the front largest. Drag to scrub, tap the front one to open it, tap another to bring it forward,
// press and hold for its options.
Item {
    id: arc
    property var apps: []
    property var colours
    property real unit: 1
    property real size: 1
    property real curve: 0.6
    property bool labels: true
    property bool themed: false
    property var pictureOf: function (app) { return ""; }
    property real pos: 0
    readonly property int count: apps.length
    readonly property int current: Math.max(0, Math.min(count - 1, Math.round(pos)))
    readonly property var currentApp: count > 0 ? apps[current] : null
    readonly property real k: unit * size * Math.max(0.52, Math.min(1.1, width / unit / 640))
    readonly property real centreY: height * 0.42
    property int bent: 0   // raised when the curve changed, so the layouts are worked out again

    signal opened(var app)
    signal held(var app)

    onCurveChanged: { SM.bend(curve); bent++; }
    Component.onCompleted: { SM.bend(curve); bent++; }
    onAppsChanged: pos = Math.max(0, Math.min(Math.max(0, count - 1), pos))

    function go(i) { snap.stop(); snap.to = Math.max(0, Math.min(count - 1, i)); snap.duration = Math.min(520, 180 + 60 * Math.abs(snap.to - pos)); snap.start(); }
    function step(by) { go((snap.running ? snap.to : current) + by); }
    function openCurrent() { if (currentApp) opened(currentApp); }

    // The card under a point: the nearest to the viewer wins. -1 for empty space.
    function cardAt(x, y) {
        var best = -1, z = -1e9;
        for (var i = Math.max(0, current - 7); i <= Math.min(count - 1, current + 7); i++) {
            var raw = SM.cardLayout(i, pos, 1);
            if (!raw) continue;
            var L = SM.scaled(raw, k), side = 86 * k, m = SM.cardMatrix(L, width / 2, centreY, width, 2 * centreY, SM.P.persp * k);
            var c = SM.project(m, width / 2, centreY), e = SM.project(m, width / 2 + side / 2, centreY), half = Math.max(side * 0.3, Math.abs(e[0] - c[0]));
            if (Math.abs(x - c[0]) <= half && Math.abs(y - c[1]) <= side * L.scale / 2 && L.z > z) { best = i; z = L.z; }
        }
        return best;
    }

    NumberAnimation { id: snap; target: arc; property: "pos"; easing.type: Easing.OutCubic }

    Repeater {
        model: arc.count
        delegate: Item {
            id: card
            objectName: "card" + index
            readonly property var app: arc.apps[index] || null
            readonly property var lay: { arc.bent; var raw = SM.cardLayout(index, arc.pos, 1); return raw ? SM.scaled(raw, arc.k) : null; }
            visible: lay !== null
            width: 86 * arc.k; height: width
            x: arc.width / 2 - width / 2; y: arc.centreY - height / 2
            z: lay ? lay.z : 0
            opacity: lay ? Math.max(0, 1 - Math.pow(Math.abs(lay.offset) / 6.8, 2)) : 0
            transform: Matrix4x4 {
                matrix: {
                    if (!card.lay) return Qt.matrix4x4();
                    var m = SM.cardMatrixLocal(card.lay, card.x, card.y, card.width, card.height, arc.width, 2 * arc.centreY, SM.P.persp * arc.k);
                    // The third row is left out: Qt draws flat, and a depth of its own would cut the card where it turns away and let it show through screens above.
                    return Qt.matrix4x4(m[0], m[1], m[2], m[3], m[4], m[5], m[6], m[7], 0, 0, 1, 0, m[12], m[13], m[14], m[15]);
                }
            }
            Loader {
                anchors.fill: parent
                active: card.visible
                sourceComponent: AppIcon { app: card.app; themed: arc.themed; picture: card.app ? arc.pictureOf(card.app) : "" }
            }
        }
    }

    Text {
        id: label
        visible: arc.labels && arc.currentApp !== null
        anchors.horizontalCenter: parent.horizontalCenter
        y: arc.centreY + 86 * arc.k * 0.925 + 22 * arc.unit
        width: arc.width - 48 * arc.unit; horizontalAlignment: Text.AlignHCenter; elide: Text.ElideRight
        text: arc.currentApp ? arc.currentApp.name : ""
        color: arc.colours.ink; font.pixelSize: 26 * arc.unit; font.weight: Font.Light
        opacity: 1 - Math.min(1, 2.4 * Math.abs(arc.pos - arc.current))
    }

    MouseArea {
        anchors.fill: parent
        property real lastX: 0; property real lastT: 0; property real speed: 0; property real moved: 0; property bool handled: false
        onPressed: { snap.stop(); lastX = mouse.x; lastT = Date.now(); speed = 0; moved = 0; handled = false; }
        onPositionChanged: {
            var now = Date.now(), dx = mouse.x - lastX, scale = 150 * arc.k / arc.size;
            moved += Math.abs(dx);
            arc.pos = Math.max(-0.4, Math.min(arc.count - 0.6, arc.pos - dx / scale));
            if (now > lastT) speed = 0.6 * speed + 0.4 * (dx / scale * 150) / ((now - lastT) / 1000);
            lastX = mouse.x; lastT = now;
        }
        onReleased: {
            if (handled || arc.count === 0) return;
            if (moved < 8 * arc.unit) {
                var i = arc.cardAt(mouse.x, mouse.y);
                if (i >= 0 && i === arc.current) arc.openCurrent(); else if (i >= 0) arc.go(i); else arc.go(arc.current);
            } else arc.go(SM.settle(arc.pos, Date.now() - lastT > 90 ? 0 : speed, arc.count));
        }
        onCanceled: if (arc.count > 0) arc.go(arc.current)
        onPressAndHold: {
            if (moved >= 8 * arc.unit) return;
            var i = arc.cardAt(mouse.x, mouse.y);
            if (i >= 0) { handled = true; arc.go(i); arc.held(arc.apps[i]); }
        }
        onWheel: arc.step(wheel.angleDelta.y > 0 || wheel.angleDelta.x > 0 ? -1 : 1)
    }
}
