package com.bos.sphere.feature.grid

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.bos.sphere.core.catalog.UsageRange
import com.bos.sphere.core.data.CalmStyle
import com.bos.sphere.core.data.ClockFormat
import com.bos.sphere.core.data.ClockSize
import com.bos.sphere.core.data.ClockStyle
import com.bos.sphere.core.data.IconShape
import com.bos.sphere.core.data.IconTint
import com.bos.sphere.core.data.IndicatorMetric
import com.bos.sphere.core.data.RadarIntensity
import com.bos.sphere.core.data.SettingsBackdrop
import com.bos.sphere.core.data.ThemeMode
import com.bos.sphere.core.data.WallpaperKind
import com.bos.sphere.core.data.WebEngine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Wave 54 (settingsVisual): the illustrations of the Glance clock, the Look page, the indicator effects, Radar's search engine and the wallpaper
 * type. Same rules as [SettingsArtHome]: one [ArtSet] per setting over every value, drawn from the ink, static.
 */
object SettingsArtLook {
    val clockStyle = ArtSet(ClockStyle.entries) { clockStyleArt(it) }
    val clockFormat = ArtSet(ClockFormat.entries) { clockFormatArt(it) }
    val clockSize = ArtSet(ClockSize.entries) { clockSizeArt(it) }
    /** Clock colour is a yes or no (false = automatic, true = the accent). */
    val clockColour = ArtSet(listOf(false, true)) { clockColourArt(it) }
    val themeMode = ArtSet(ThemeMode.entries) { themeModeArt(it) }
    val iconShape = ArtSet(IconShape.entries) { iconShapeArt(it) }
    val iconTint = ArtSet(IconTint.entries) { iconTintArt(it) }
    val backdrop = ArtSet(SettingsBackdrop.entries) { backdropArt(it) }
    /** Calm style (wave 55): Off, Regular and the four ambient styles. */
    val calm = ArtSet(CalmStyle.entries) { calmArt(it) }
    val metric = ArtSet(IndicatorMetric.entries) { metricArt(it) }
    val webEngine = ArtSet(WebEngine.entries) { webEngineArt(it) }
    val wallpaperKind = ArtSet(WallpaperKind.entries) { wallpaperKindArt(it) }
    val radarIntensity = ArtSet(RadarIntensity.entries) { radarIntensityArt(it) }
    val usageRange = ArtSet(UsageRange.entries) { usageRangeArt(it) }

    private val SampleHues = listOf(Color(0xFFFF6B6B), Color(0xFF3A86FF), Color(0xFFFFB703), Color(0xFF06D6A0))

    // ---- clock ------------------------------------------------------------------------------------------------------------------------------------

    private fun clockStyleArt(s: ClockStyle): VisualArt = { ink ->
        val w = size.width; val h = size.height; val cx = w / 2f
        when (s) {
            ClockStyle.BigDigital -> { digits2(10, cx, h * 0.1f, w * 0.17f, h * 0.38f, dp(2.4f), ink.strong); digits2(9, cx, h * 0.54f, w * 0.17f, h * 0.38f, dp(2.4f), ink.soft) }
            ClockStyle.BigDigitalLine -> {
                val dw = w * 0.115f; val th = dp(1.9f); val y = h * 0.28f; val dh = h * 0.44f
                digit(1, cx - dw * 3.0f, y, dw, dh, th, ink.strong); digit(0, cx - dw * 1.6f, y, dw, dh, th, ink.strong)
                drawCircle(ink.strong, dp(1.6f), Offset(cx, h * 0.42f)); drawCircle(ink.strong, dp(1.6f), Offset(cx, h * 0.58f))
                digit(0, cx + dw * 0.5f, y, dw, dh, th, ink.strong); digit(9, cx + dw * 1.9f, y, dw, dh, th, ink.strong)
            }
            ClockStyle.AnalogClassic -> {
                val c = Offset(cx, h / 2f); val r = h * 0.4f
                drawCircle(ink.soft, r, c, style = Stroke(dp(1.1f)))
                for (k in 0 until 12) {
                    val a = (PI / 6 * k).toFloat(); val l = if (k % 3 == 0) 0.18f else 0.1f
                    drawLine(ink.soft, Offset(c.x + r * 0.82f * sin(a), c.y - r * 0.82f * cos(a)), Offset(c.x + r * (0.82f + l * 0.9f) * sin(a), c.y - r * (0.82f + l * 0.9f) * cos(a)), dp(1.0f))
                }
                drawLine(ink.strong, c, Offset(c.x + r * 0.45f * sin(2.4f), c.y - r * 0.45f * cos(2.4f)), dp(1.5f), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(ink.strong, c, Offset(c.x + r * 0.7f * sin(0.3f), c.y - r * 0.7f * cos(0.3f)), dp(1.1f), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(ink.strong, dp(2f), c)
            }
            ClockStyle.AnalogMinimal -> {
                val c = Offset(cx, h / 2f); val r = h * 0.4f
                drawLine(ink.strong, c, Offset(c.x + r * 0.5f * sin(2.4f), c.y - r * 0.5f * cos(2.4f)), dp(2.2f), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(ink.soft, c, Offset(c.x + r * 0.85f * sin(0.3f), c.y - r * 0.85f * cos(0.3f)), dp(1.4f), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(ink.strong, dp(2.4f), c)
            }
            ClockStyle.Word -> {
                // a word clock: lines of letters, the few that spell the time are lit
                val rows = 5; val cols = 6
                for (r in 0 until rows) for (c in 0 until cols) {
                    val lit = (r == 1 && c in 1..3) || (r == 3 && c in 2..5)
                    drawRoundRect(if (lit) ink.strong else ink.faint, Offset(w * (0.2f + c * 0.1f), h * (0.16f + r * 0.14f)), Size(dp(5f), dp(5f)), CornerRadius(dp(1.4f)))
                }
            }
            ClockStyle.Off -> {
                val c = Offset(cx, h / 2f); val r = h * 0.3f
                drawCircle(ink.faint, r, c, style = Stroke(dp(1.1f)))
                drawLine(ink.soft, Offset(c.x - r * 0.7f, c.y + r * 0.7f), Offset(c.x + r * 0.7f, c.y - r * 0.7f), dp(1.3f), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }

    private fun clockFormatArt(f: ClockFormat): VisualArt = { ink ->
        val w = size.width; val h = size.height; val dw = w * 0.1f; val th = dp(1.9f); val y = h * 0.2f; val dh = h * 0.42f
        val (a, b) = if (f == ClockFormat.Hour24) 2 to 2 else 1 to 0
        val x0 = w * 0.12f
        digit(a, x0, y, dw, dh, th, ink.strong); digit(b, x0 + dw * 1.5f, y, dw, dh, th, ink.strong)
        drawCircle(ink.strong, dp(1.3f), Offset(x0 + dw * 3.05f, h * 0.34f)); drawCircle(ink.strong, dp(1.3f), Offset(x0 + dw * 3.05f, h * 0.48f))
        digit(3, x0 + dw * 3.6f, y, dw, dh, th, ink.strong); digit(0, x0 + dw * 5.1f, y, dw, dh, th, ink.strong)
        when (f) {
            ClockFormat.Hour12 -> rect(ink.soft, 0.6f, 0.72f, 0.22f, 0.14f, 0.5f) // the AM or PM mark
            ClockFormat.Hour24 -> line(ink.faint, 0.18f, 0.79f, 0.82f, 0.79f, 1.0f)
            ClockFormat.System -> { rect(ink.faint, 0.2f, 0.72f, 0.18f, 0.14f, 0.5f, stroke = 0.8f); rect(ink.soft, 0.6f, 0.72f, 0.22f, 0.14f, 0.5f) } // wave 58: either form, as the device says
        }
    }

    private fun clockSizeArt(s: ClockSize): VisualArt = { ink ->
        val w = size.width; val h = size.height
        rect(ink.faint, 0.12f, 0.1f, 0.76f, 0.8f, 0.1f, stroke = 0.8f)
        val f = s.factor
        val dh = h * 0.56f * f; val dw = dh * 0.5f; val gap = dw * 0.4f
        val x = (w - (2 * dw + gap)) / 2f
        digit(1, x, (h - dh) / 2f, dw, dh, dp(2.2f) * (0.6f + f * 0.5f), ink.strong); digit(2, x + dw + gap, (h - dh) / 2f, dw, dh, dp(2.2f) * (0.6f + f * 0.5f), ink.strong)
    }

    private fun clockColourArt(accent: Boolean): VisualArt = { ink ->
        val w = size.width; val h = size.height; val dh = h * 0.5f; val dw = dh * 0.5f; val th = dp(3f)
        val x = (w - (2 * dw + dw * 0.4f)) / 2f; val y = (h - dh) / 2f
        if (accent) {
            digit(1, x, y, dw, dh, th, ink.accent); digit(2, x + dw * 1.4f, y, dw, dh, th, ink.accent)
        } else {
            // automatic: white on a dark wallpaper, dark on a light one
            drawRoundRect(Color(0xFF20232C), Offset(0f, 0f), Size(w / 2f, h))
            drawRoundRect(Color(0xFFE9EBF2), Offset(w / 2f, 0f), Size(w / 2f, h))
            digit(1, x, y, dw, dh, th, Color.White); digit(2, x + dw * 1.4f, y, dw, dh, th, Color(0xFF20232C))
        }
    }

    // ---- look -------------------------------------------------------------------------------------------------------------------------------------

    private fun themeModeArt(m: ThemeMode): VisualArt = { ink ->
        val (bg, surface, text) = when (m) {
            ThemeMode.Dark -> Triple(Color(0xFF0A0B10), Color(0xFF161922), Color(0xFFE7E9F0))
            ThemeMode.Amoled -> Triple(Color(0xFF000000), Color(0xFF0B0C10), Color(0xFFE7E9F0))
            ThemeMode.Light -> Triple(Color(0xFFF3F4F8), Color(0xFFFFFFFF), Color(0xFF0E1018))
        }
        val (o, sz) = phoneFrame(ink, fill = bg)
        drawRoundRect(surface, Offset(o.x + sz.width * 0.12f, o.y + sz.height * 0.12f), Size(sz.width * 0.76f, sz.height * 0.22f), CornerRadius(dp(3f)))
        drawRoundRect(text.copy(alpha = 0.8f), Offset(o.x + sz.width * 0.12f, o.y + sz.height * 0.44f), Size(sz.width * 0.5f, sz.height * 0.06f), CornerRadius(dp(2f)))
        drawRoundRect(ink.accent, Offset(o.x + sz.width * 0.12f, o.y + sz.height * 0.58f), Size(sz.width * 0.4f, sz.height * 0.14f), CornerRadius(dp(3f)))
    }

    private fun iconShapeArt(s: IconShape): VisualArt = { ink ->
        val e = size.height * 0.56f; val c = Offset(size.width / 2f, size.height / 2f); val o = Offset(c.x - e / 2f, c.y - e / 2f)
        val fill = ink.strong
        when (s) {
            IconShape.Original -> {
                // the app's own artwork, unclipped: a loose cluster of shapes
                drawRoundRect(SampleHues[0], Offset(o.x, o.y + e * 0.2f), Size(e * 0.6f, e * 0.6f), CornerRadius(e * 0.1f))
                drawCircle(SampleHues[1], e * 0.28f, Offset(o.x + e * 0.72f, o.y + e * 0.3f))
                drawCircle(SampleHues[2], e * 0.2f, Offset(o.x + e * 0.62f, o.y + e * 0.78f))
            }
            IconShape.Rounded -> drawRoundRect(fill, o, Size(e, e), CornerRadius(e * 0.24f))
            IconShape.Squircle -> {
                val p = Path()
                val n = 60
                for (i in 0..n) {
                    val t = (2 * PI * i / n).toFloat(); val ct = cos(t); val st = sin(t)
                    val x = c.x + e / 2f * Math.signum(ct) * Math.pow(Math.abs(ct).toDouble(), 0.5).toFloat()
                    val y = c.y + e / 2f * Math.signum(st) * Math.pow(Math.abs(st).toDouble(), 0.5).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close(); drawPath(p, fill)
            }
            IconShape.Circle -> drawCircle(fill, e / 2f, c)
            IconShape.Square -> drawRect(fill, o, Size(e, e))
        }
    }

    private fun iconTintArt(t: IconTint): VisualArt = { ink ->
        val e = size.height * 0.28f; val gap = e * 0.4f; val total = e * 2 + gap
        val x0 = (size.width - total) / 2f; val y0 = (size.height - total) / 2f
        for (i in 0 until 4) {
            val col = when (t) {
                IconTint.None -> SampleHues[i]
                IconTint.Accent -> ink.accent.copy(alpha = 1f - i * 0.12f)
                IconTint.Mono -> ink.strong.copy(alpha = 0.95f - i * 0.18f)
            }
            drawRoundRect(col, Offset(x0 + (i % 2) * (e + gap), y0 + (i / 2) * (e + gap)), Size(e, e), CornerRadius(e * 0.28f))
        }
    }

    private fun backdropArt(b: SettingsBackdrop): VisualArt = { ink ->
        val (o, sz) = phoneFrame(ink)
        val r = CornerRadius(dp(5f))
        when (b) {
            SettingsBackdrop.Wallpaper -> {
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFF3B4C7A), Color(0xFF6C4A7A), Color(0xFFB36B5A)), Offset(o.x, o.y), Offset(o.x + sz.width, o.y + sz.height)), o, sz, r, alpha = 0.7f)
                drawRoundRect(Color(0x73000000), o, sz, r)
            }
            SettingsBackdrop.Black -> drawRoundRect(Color.Black, o, sz, r)
        }
        drawRoundRect(ink.soft, o, sz, r, style = Stroke(dp(1.1f)))
        for (i in 0 until 3) drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(o.x + sz.width * 0.14f, o.y + sz.height * (0.2f + i * 0.2f)), Size(sz.width * 0.72f, sz.height * 0.12f), CornerRadius(dp(3f)))
    }

    // ---- indicator effects ------------------------------------------------------------------------------------------------------------------------

    private val Healthy = Color(0xFF3DDC84)
    private val Warn = Color(0xFFFFB703)
    private val Bad = Color(0xFFFF5252)

    private fun calmArt(e: CalmStyle): VisualArt = { ink ->
        val box = phoneFrame(ink)
        val (o, sz) = box
        fun dotsAlong(xs: List<Pair<Float, Float>>) { for ((i, p) in xs.withIndex()) dotIn(box, Healthy.copy(alpha = 0.4f + 0.6f * ((i % 4) / 3f)), p.first, p.second, 1.2f + 1.0f * ((i % 4) / 3f)) }
        when (e) {
            CalmStyle.None -> { appGridIn(box, ink.faint, 2, 3); lineIn(box, ink.strong, 0.3f, 0.35f, 0.7f, 0.65f, 1.4f); lineIn(box, ink.strong, 0.7f, 0.35f, 0.3f, 0.65f, 1.4f) }
            CalmStyle.Regular -> {
                appGridIn(box, ink.faint, 2, 3, top = 0.3f)
                // signal bars and a small battery, as drawn at the top of the home
                for (i in 0 until 4) {
                    val bh = sz.height * (0.025f + i * 0.012f)
                    drawRoundRect(if (i < 3) ink.strong else ink.faint, Offset(o.x + sz.width * (0.2f + i * 0.07f), o.y + sz.height * 0.17f - bh), Size(sz.width * 0.05f, bh), CornerRadius(dp(0.8f)))
                }
                drawRoundRect(ink.strong, Offset(o.x + sz.width * 0.56f, o.y + sz.height * 0.115f), Size(sz.width * 0.24f, sz.height * 0.07f), CornerRadius(dp(1.5f)), style = Stroke(dp(0.8f)))
                drawRoundRect(Healthy, Offset(o.x + sz.width * 0.595f, o.y + sz.height * 0.13f), Size(sz.width * 0.12f, sz.height * 0.04f), CornerRadius(dp(0.8f)))
            }
            CalmStyle.EdgeDots -> {
                appGridIn(box, ink.faint, 2, 3)
                val pts = ArrayList<Pair<Float, Float>>()
                for (k in 0 until 9) { val f = 0.08f + k * 0.105f; pts += 0.07f to f; pts += 0.93f to f }
                for (k in 0 until 4) { val f = 0.25f + k * 0.17f; pts += f to 0.04f; pts += f to 0.96f }
                dotsAlong(pts)
            }
            CalmStyle.CornerBloom -> {
                appGridIn(box, ink.faint, 2, 3)
                // start angle of the quarter that points into the screen: top-left 0, top-right 90, bottom-right 180, bottom-left 270
                for ((cx, cy, start) in listOf(Triple(0f, 0f, 0f), Triple(1f, 0f, 90f), Triple(1f, 1f, 180f), Triple(0f, 1f, 270f))) {
                    val c = Offset(o.x + sz.width * cx, o.y + sz.height * cy)
                    for (k in 1..3) { val r = sz.width * 0.11f * k; drawArc(Healthy.copy(alpha = 0.8f - k * 0.22f), start, 90f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(dp(1.0f))) }
                    drawCircle(Healthy, dp(1.6f), c)
                }
            }
            CalmStyle.BottomGlow -> {
                appGridIn(box, ink.faint, 2, 3)
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Healthy.copy(alpha = 0.55f)), startY = o.y + sz.height * 0.8f, endY = o.y + sz.height), Offset(o.x, o.y + sz.height * 0.8f), Size(sz.width, sz.height * 0.2f))
                drawLine(Healthy, Offset(o.x + sz.width * 0.1f, o.y + sz.height - dp(1.2f)), Offset(o.x + sz.width * 0.9f, o.y + sz.height - dp(1.2f)), dp(1.1f))
            }
            CalmStyle.Beam -> {
                appGridIn(box, ink.faint, 2, 3)
                lineIn(box, ink.faint, 0.93f, 0.12f, 0.93f, 0.88f, 1.0f)
                lineIn(box, Healthy, 0.93f, 0.4f, 0.93f, 0.88f, 1.5f)
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Healthy.copy(alpha = 0.4f)), startX = o.x + sz.width * 0.8f, endX = o.x + sz.width * 0.93f), Offset(o.x + sz.width * 0.8f, o.y + sz.height * 0.4f), Size(sz.width * 0.13f, sz.height * 0.48f))
            }
        }
    }

    private fun metricArt(m: IndicatorMetric): VisualArt = { ink ->
        when (m) {
            IndicatorMetric.Signal -> for (i in 0 until 4) rect(if (i < 3) ink.strong else ink.faint, 0.26f + i * 0.14f, 0.7f - i * 0.15f, 0.09f, 0.15f * (i + 1) + 0.02f, 0.3f)
            IndicatorMetric.Battery -> {
                rect(ink.soft, 0.2f, 0.34f, 0.54f, 0.34f, 0.2f, stroke = 1.1f)
                rect(ink.soft, 0.76f, 0.44f, 0.06f, 0.14f, 0.3f)
                rect(Healthy, 0.24f, 0.4f, 0.32f, 0.22f, 0.15f)
            }
        }
    }

    // ---- Radar and wallpaper ----------------------------------------------------------------------------------------------------------------------

    /**
     * Owner request (wave 86, part 2): "actual icons of those providers", not a stand-in glyph. Five of the six
     * are the engine's own real published mark, drawn from its exact vector path data (Simple Icons, CC0-licensed,
     * https://simpleicons.org - built for exactly this "identify the real brand" use, same as a browser's own
     * search-engine picker) in that brand's own published colour, via [svgIcon] - still code, no bitmap, just real
     * path data instead of a hand-drawn approximation. [ink] is unused - a brand mark keeps its own colour in both
     * themes. Bing is the one exception: as of this writing it is not in Simple Icons' current catalogue (an older
     * "bing.svg" file is still served from its CDN, but it is absent from the maintained icon index - too
     * unreliable a source to depend on for "the real logo"), so it keeps a plain, original ribbon glyph rather
     * than a claimed-exact reproduction.
     */
    private fun webEngineArt(e: WebEngine): VisualArt = { _ ->
        when (e) {
            WebEngine.Google -> svgIcon(
                "M12.48 10.92v3.28h7.84c-.24 1.84-.853 3.187-1.787 4.133-1.147 1.147-2.933 2.4-6.053 2.4-4.827 0-8.6-3.893-8.6-8.72s3.773-8.72 8.6-8.72c2.6 0 4.507 1.027 5.907 2.347l2.307-2.307C18.747 1.44 16.133 0 12.48 0 5.867 0 .307 5.387.307 12s5.56 12 12.173 12c3.573 0 6.267-1.173 8.373-3.36 2.16-2.16 2.84-5.213 2.84-7.667 0-.76-.053-1.467-.173-2.053H12.48z",
                Color(0xFF4285F4),
            )
            WebEngine.DuckDuckGo -> svgIcon(
                "M12 0C5.37 0 0 5.37 0 12s5.37 12 12 12 12-5.37 12-12S18.63 0 12 0zm0 .984C18.083.984 23.016 5.916 23.016 12S18.084 23.016 12 23.016.984 18.084.984 12C.984 5.917 5.916.984 12 .984zm0 .938C6.434 1.922 1.922 6.434 1.922 12c0 4.437 2.867 8.205 6.85 9.55-.237-.82-.776-2.753-1.6-6.052-1.184-4.741-2.064-8.606 2.379-9.813.047-.011.064-.064.03-.093-.514-.467-1.382-.548-2.233-.38a.06.06 0 0 1-.07-.058c0-.011 0-.023.011-.035.205-.286.572-.507.822-.64a1.843 1.843 0 0 0-.607-.335c-.059-.022-.059-.12-.006-.144.006-.006.012-.012.024-.012 1.749-.233 3.586.292 4.49 1.448.011.011.023.017.035.023 2.968.635 3.509 4.837 3.328 5.998a9.607 9.607 0 0 0 2.346-.576c.746-.286 1.008-.222 1.101-.053.1.193-.018.513-.28.81-.496.567-1.393 1.01-2.974 1.137-.546.044-1.029.024-1.445.006-.789-.035-1.339-.059-1.633.39-.192.298-.041.998 1.487 1.22 1.09.157 2.078.047 2.798-.034.643-.07 1.073-.118 1.172.069.21.402-.996 1.207-3.066 1.224-.158 0-.315-.006-.467-.011-1.283-.065-2.227-.414-2.816-.735a.094.094 0 0 1-.035-.017c-.105-.059-.31.045-.188.267.07.134.444.478 1.004.776-.058.466.087 1.184.338 2l.088-.016c.041-.009.087-.019.134-.025.507-.082.775.012.926.175.717-.536 1.913-1.294 2.03-1.154.583.694.66 2.332.53 2.99-.004.012-.017.024-.04.035-.274.117-1.783-.296-1.783-.511-.059-1.075-.26-1.173-.493-1.225h-.156c.006.006.012.018.018.03l.052.12c.093.257.24 1.063.13 1.26-.112.199-.835.297-1.284.303-.443.006-.543-.158-.637-.408-.07-.204-.103-.675-.103-.95a.857.857 0 0 1 .012-.216c-.134.058-.333.193-.397.281-.017.262-.017.682.123 1.149.07.221-1.518 1.164-1.74.99-.227-.181-.634-1.952-.459-2.67-.187.017-.338.075-.42.191-.367.508.093 2.933.582 3.248.257.169 1.54-.553 2.176-1.095.105.145.305.158.553.158.326-.012.782-.06 1.103-.158.192.45.423.972.613 1.388 4.47-1.032 7.803-5.037 7.803-9.82 0-5.566-4.512-10.078-10.078-10.078zm1.791 5.646c-.42 0-.678.146-.795.332-.023.047.047.094.094.07.14-.075.357-.161.701-.156.328.006.516.09.67.159l.023.01c.041.017.088-.03.059-.065-.134-.18-.332-.35-.752-.35zm-5.078.198a1.24 1.24 0 0 0-.522.082c-.454.169-.67.526-.67.76 0 .051.112.057.141.011.081-.123.21-.31.617-.478.408-.17.73-.146.951-.094.047.012.083-.041.041-.07a.989.989 0 0 0-.558-.211zm5.434 1.423a.651.651 0 0 0-.655.647.652.652 0 0 0 1.307 0 .646.646 0 0 0-.652-.647zm.283.262h.008a.17.17 0 0 1 .17.17c0 .093-.077.17-.17.17a.17.17 0 0 1-.17-.17c0-.09.072-.165.162-.17zm-5.358.076a.752.752 0 0 0-.758.758c0 .42.338.758.758.758s.758-.337.758-.758a.756.756 0 0 0-.758-.758zm.328.303h.01c.112 0 .2.089.2.2 0 .11-.088.197-.2.197a.195.195 0 0 1-.197-.198c0-.107.082-.194.187-.199z",
                Color(0xFFDE5833),
            )
            WebEngine.Bing -> {
                // not sourced from a trademarked logo file (see the class doc above): a plain original ribbon.
                val c = Offset(size.width / 2f, size.height / 2f); val r = minOf(size.width, size.height) * 0.34f
                drawCircle(Color(0xFF008373), r, c)
                val p = Path().apply {
                    moveTo(c.x - r * 0.26f, c.y - r * 0.52f)
                    lineTo(c.x - r * 0.26f, c.y + r * 0.2f)
                    quadraticTo(c.x - r * 0.26f, c.y + r * 0.48f, c.x, c.y + r * 0.44f)
                    quadraticTo(c.x + r * 0.48f, c.y + r * 0.36f, c.x + r * 0.40f, c.y)
                    quadraticTo(c.x + r * 0.34f, c.y - r * 0.22f, c.x, c.y - r * 0.04f)
                    lineTo(c.x, c.y - r * 0.52f)
                    close()
                }
                drawPath(p, Color.White)
            }
            WebEngine.Brave -> svgIcon(
                "M15.68 0l2.096 2.38s1.84-.512 2.709.358c.868.87 1.584 1.638 1.584 1.638l-.562 1.381.715 2.047s-2.104 7.98-2.35 8.955c-.486 1.919-.818 2.66-2.198 3.633-1.38.972-3.884 2.66-4.293 2.916-.409.256-.92.692-1.38.692-.46 0-.97-.436-1.38-.692a185.796 185.796 0 01-4.293-2.916c-1.38-.973-1.712-1.714-2.197-3.633-.247-.975-2.351-8.955-2.351-8.955l.715-2.047-.562-1.381s.716-.768 1.585-1.638c.868-.87 2.708-.358 2.708-.358L8.321 0h7.36zm-3.679 14.936c-.14 0-1.038.317-1.758.69-.72.373-1.242.637-1.409.742-.167.104-.065.301.087.409.152.107 2.194 1.69 2.393 1.866.198.175.489.464.687.464.198 0 .49-.29.688-.464.198-.175 2.24-1.759 2.392-1.866.152-.108.254-.305.087-.41-.167-.104-.689-.368-1.41-.741-.72-.373-1.617-.69-1.757-.69zm0-11.278s-.409.001-1.022.206-1.278.46-1.584.46c-.307 0-2.581-.434-2.581-.434S4.119 7.152 4.119 7.849c0 .697.339.881.68 1.243l2.02 2.149c.192.203.59.511.356 1.066-.235.555-.58 1.26-.196 1.977.384.716 1.042 1.194 1.464 1.115.421-.08 1.412-.598 1.776-.834.364-.237 1.518-1.19 1.518-1.554 0-.365-1.193-1.02-1.413-1.168-.22-.15-1.226-.725-1.247-.95-.02-.227-.012-.293.284-.851.297-.559.831-1.304.742-1.8-.089-.495-.95-.753-1.565-.986-.615-.232-1.799-.671-1.947-.74-.148-.068-.11-.133.339-.175.448-.043 1.719-.212 2.292-.052.573.16 1.552.403 1.632.532.079.13.149.134.067.579-.081.445-.5 2.581-.541 2.96-.04.38-.12.63.288.724.409.094 1.097.256 1.333.256s.924-.162 1.333-.256c.408-.093.329-.344.288-.723-.04-.38-.46-2.516-.541-2.961-.082-.445-.012-.45.067-.579.08-.129 1.059-.372 1.632-.532.573-.16 1.845.009 2.292.052.449.042.487.107.339.175-.148.069-1.332.508-1.947.74-.615.233-1.476.49-1.565.986-.09.496.445 1.241.742 1.8.297.558.304.624.284.85-.02.226-1.026.802-1.247.95-.22.15-1.413.804-1.413 1.169 0 .364 1.154 1.317 1.518 1.554.364.236 1.355.755 1.776.834.422.079 1.08-.4 1.464-1.115.384-.716.039-1.422-.195-1.977-.235-.555.163-.863.355-1.066l2.02-2.149c.341-.362.68-.546.68-1.243 0-.697-2.695-3.96-2.695-3.96s-2.274.436-2.58.436c-.307 0-.972-.256-1.585-.461-.613-.205-1.022-.206-1.022-.206z",
                Color(0xFFFB542B),
            )
            WebEngine.Ecosia -> svgIcon(
                "M15.198 6.818H8.786v10.48h6.412v-3.342h-3.98v-1.262H13.8V11.42h-2.584v-1.261h3.981zM11.972.06A12.003 12.003 0 0 0 0 12.064a12.003 12.003 0 0 0 10.083 11.848c.068-1.277.196-2.723.434-3.652v-.014c0-.005 0-.007-.01-.012 0-.005-.01-.007-.012-.009 0-.002-.01-.002-.014-.002h-.356c-2.307 0-5.943-.333-6.916-3.45-1.458-4.642 2.025-6.314 3.484-4.97 0 .004.012.008.019.008.01 0 .014 0 .02-.005.01-.005.013-.009.015-.016v-.021c-.322-.945-2.148-6.867 2.64-8.496 4.08-1.369 8.07 1.491 7.461 5.265v.017c0 .007.01.012.012.014 0 .002.012.005.016.005 0 0 .012-.002.016-.005.298-.246 1.603-1.186 2.919-.148 1.247.982.844 3.73-1.627 5.003-.01.002-.014.007-.02.014v.023c0 .01.01.014.015.02.01.004.016.004.023.001 1.596-.239 4.316 1.193 2.11 4.375-1.447 2.1-4.71 2.365-6.168 2.365h-1.071s-.01 0-.012.002c0 .002-.01.005-.012.007 0 .002 0 .005-.01.009v.012c-.021.751.331 2.304.693 3.688A12.003 12.003 0 0 0 24 12.063 12.003 12.003 0 0 0 11.997.06a12.003 12.003 0 0 0-.03 0z",
                Color(0xFF008009),
            )
            WebEngine.Startpage -> svgIcon(
                "m16.885 14.254.04-.06a8.723 8.723 0 0 0 1.851-4.309c-1.334 0-2.648 0-3.982.04a4.901 4.901 0 0 1-4.758 3.696 4.948 4.948 0 0 1-4.56-3.044 89.632 89.632 0 0 0-3.941.514c1.035 3.697 4.46 6.405 8.501 6.405a8.76 8.76 0 0 0 3.743-.83l.06-.02.04.04 5.455 6.603c.378.454.916.711 1.513.711.458 0 .896-.158 1.234-.435.399-.336.657-.79.697-1.304.04-.514-.1-1.009-.438-1.424zM5.118 8.56c.1-2.59 2.27-4.685 4.918-4.685a4.911 4.911 0 0 1 4.898 4.389c1.314.02 2.608.04 3.922.099C18.616 3.717 14.754 0 10.036 0c-4.858 0-8.82 3.934-8.82 8.758v.178a86.7 86.7 0 0 1 3.902-.376z",
                Color(0xFF6563FF),
            )
        }
    }

    private fun wallpaperKindArt(k: WallpaperKind): VisualArt = { ink ->
        val (o, sz) = phoneFrame(ink)
        val r = CornerRadius(dp(5f))
        when (k) {
            WallpaperKind.Solid -> drawRoundRect(ink.accent, o, sz, r)
            WallpaperKind.Gradient -> drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFF8A65), Color(0xFF7C4DFF)), Offset(o.x, o.y), Offset(o.x + sz.width, o.y + sz.height)), o, sz, r)
            WallpaperKind.Live -> {
                drawRoundRect(Color(0xFF0B1220), o, sz, r)
                val c = Offset(o.x + sz.width / 2f, o.y + sz.height * 0.55f)
                for (i in 1..3) drawCircle(Color(0xFF42E8FF).copy(alpha = 0.7f - i * 0.15f), sz.width * 0.17f * i, c, style = Stroke(dp(1.0f)))
                drawCircle(Color(0xFF42E8FF), dp(2.4f), c)
            }
            WallpaperKind.System -> {
                drawRoundRect(Color(0xFF202028), o, sz, r)
                val c = Offset(o.x + sz.width / 2f, o.y + sz.height / 2f)
                for (i in 0 until 8) { val a = (PI / 4 * i).toFloat(); drawLine(Color.White.copy(alpha = 0.8f), Offset(c.x + dp(6f) * cos(a), c.y + dp(6f) * sin(a)), Offset(c.x + dp(9f) * cos(a), c.y + dp(9f) * sin(a)), dp(1.4f)) }
                drawCircle(Color.White.copy(alpha = 0.8f), dp(6f), c, style = Stroke(dp(1.3f)))
            }
            WallpaperKind.Music -> {
                drawRoundRect(Color(0xFF0B0A1A), o, sz, r)
                val n = 7; val pitch = sz.width / (n + 1f); val rise = floatArrayOf(0.30f, 0.52f, 0.40f, 0.74f, 0.58f, 0.36f, 0.22f)
                for (i in 0 until n) {
                    val x = o.x + pitch * (i + 1); val steps = (rise[i] * 9f).toInt()
                    for (k in 0..steps) { val y = o.y + sz.height * (0.92f - k * 0.075f); drawLine(ink.accent.copy(alpha = 0.55f + 0.45f * k / 9f), Offset(x - pitch * 0.32f, y + dp(0.7f)), Offset(x + pitch * 0.32f, y - dp(0.7f)), dp(1.5f)) }
                }
            }
            WallpaperKind.Picture -> {
                drawRoundRect(Color(0xFF3A5E8C), o, sz, r)
                val m = Path().apply {
                    moveTo(o.x, o.y + sz.height); lineTo(o.x + sz.width * 0.35f, o.y + sz.height * 0.45f); lineTo(o.x + sz.width * 0.6f, o.y + sz.height * 0.72f)
                    lineTo(o.x + sz.width * 0.78f, o.y + sz.height * 0.55f); lineTo(o.x + sz.width, o.y + sz.height * 0.8f); lineTo(o.x + sz.width, o.y + sz.height); close()
                }
                drawPath(m, Color(0xFF2C3E2E), style = androidx.compose.ui.graphics.drawscope.Fill)
                drawCircle(Color(0xFFFFE08A), dp(4f), Offset(o.x + sz.width * 0.74f, o.y + sz.height * 0.22f))
            }
        }
        drawRoundRect(ink.soft, o, sz, r, style = Stroke(dp(1.1f)))
    }

    private fun radarIntensityArt(i: RadarIntensity): VisualArt = { ink ->
        val amp = if (i == RadarIntensity.Subtle) 0.07f else 0.2f
        for (row in 0 until 3) {
            val p = Path()
            for (s in 0..24) {
                val x = size.width * (0.12f + 0.76f * s / 24f); val y = size.height * (0.28f + row * 0.22f) + size.height * amp * sin(s * 0.7f + row)
                if (s == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            drawPath(p, if (row == 1) ink.strong else ink.soft, style = Stroke(dp(1.1f), join = StrokeJoin.Round))
        }
    }

    private fun usageRangeArt(r: UsageRange): VisualArt = { ink ->
        val n = if (r == UsageRange.Today) 1 else 7
        val bw = size.width * (if (n == 1) 0.2f else 0.075f); val gap = size.width * 0.03f
        val total = n * bw + (n - 1) * gap; val x0 = (size.width - total) / 2f
        for (k in 0 until n) {
            val h = size.height * (if (n == 1) 0.5f else 0.2f + 0.08f * ((k * 3) % 5))
            drawRoundRect(if (k == n - 1) ink.strong else ink.soft, Offset(x0 + k * (bw + gap), size.height * 0.8f - h), Size(bw, h), CornerRadius(dp(1.5f)))
        }
    }
}
