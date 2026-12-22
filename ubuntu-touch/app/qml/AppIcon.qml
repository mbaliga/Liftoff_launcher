import QtQuick 2.12

// An app's own icon with softened corners, straight on the background: no tile behind it. Without a readable picture, the
// first letter in a colour of its own.
Item {
    id: icon
    property var app: null
    property bool themed: false
    property string picture: ""
    readonly property bool drawn: image.status === Image.Ready

    function hue(text) { var h = 0; for (var i = 0; i < text.length; i++) h = (h * 31 + text.charCodeAt(i)) % 360; return h / 360; }

    Image {
        id: image
        anchors.fill: parent
        source: icon.picture
        sourceSize: { var side = Math.max(128, Math.ceil(icon.width * 2)); return Qt.size(side, side); }
        fillMode: Image.PreserveAspectFit
        asynchronous: true; smooth: true; mipmap: true
        visible: icon.drawn
        layer.enabled: icon.drawn && GraphicsInfo.api !== GraphicsInfo.Software
        layer.smooth: true; layer.mipmap: true
        layer.effect: ShaderEffect {
            property real r: 0.24
            fragmentShader: "
                varying highp vec2 qt_TexCoord0;
                uniform sampler2D source;
                uniform lowp float qt_Opacity;
                uniform highp float r;
                void main() {
                    highp vec2 p = abs(qt_TexCoord0 - vec2(0.5)) - vec2(0.5 - r);
                    highp float d = length(max(p, vec2(0.0))) + min(max(p.x, p.y), 0.0) - r;
                    gl_FragColor = texture2D(source, qt_TexCoord0) * (1.0 - smoothstep(-0.015, 0.0, d)) * qt_Opacity;
                }"
        }
    }
    Rectangle {
        anchors.fill: parent
        visible: !icon.drawn
        radius: width * 0.38
        gradient: Gradient {
            GradientStop { position: 0; color: Qt.hsla(icon.hue(icon.app ? icon.app.id : ""), 0.55, 0.62, 1) }
            GradientStop { position: 1; color: Qt.hsla(icon.hue(icon.app ? icon.app.id : ""), 0.60, 0.36, 1) }
        }
        Text {
            anchors.centerIn: parent
            text: icon.app ? icon.app.name.charAt(0).toUpperCase() : ""
            color: "white"; font.pixelSize: icon.width * 0.46; font.weight: Font.Light
        }
    }
}
