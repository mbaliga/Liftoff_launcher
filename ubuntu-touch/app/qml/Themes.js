// The colours of each theme. No Qt imports (node-tested for contrast).
var ACCENT = {
    violet: { dark: "#A995FF", light: "#5B3FE0" },
    lime:   { dark: "#E6FF3D", light: "#5C6B00" },
    cyan:   { dark: "#5CE6FF", light: "#00687A" },
    coral:  { dark: "#FF9A85", light: "#B0341C" }
};
var THEME = {
    night: { dark: true,  top: "#1B1F3A", bottom: "#07080F", horizon: "#3A3170", ink: "#F2F3FA", dim: "#A9AEC6", dot: "#FFFFFF" },
    black: { dark: true,  top: "#000000", bottom: "#000000", horizon: "#15151C", ink: "#FFFFFF", dim: "#A0A0A8", dot: "#FFFFFF" },
    paper: { dark: false, top: "#FBFAF6", bottom: "#E7E4DA", horizon: "#FFFFFF", ink: "#16161C", dim: "#55555F", dot: "#000000" }
};
function colours(theme, accent) {
    var t = THEME[theme] || THEME.night, a = ACCENT[accent] || ACCENT.violet;
    return { dark: t.dark, top: t.top, bottom: t.bottom, horizon: t.horizon, ink: t.ink, dim: t.dim, dot: t.dot, accent: t.dark ? a.dark : a.light };
}
function luminance(hex) {
    var c = [1, 3, 5].map(function (i) { var v = parseInt(hex.substr(i, 2), 16) / 255; return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4); });
    return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
}
function contrast(a, b) { var x = luminance(a), y = luminance(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); }

if (typeof module !== "undefined" && module.exports) module.exports = { ACCENT: ACCENT, THEME: THEME, colours: colours, contrast: contrast };
