package com.bos.sphere.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** W84 (owner screenshot: "like it has grown out of the edge of the phone"): source audit that the rail keeps the tuned bulge, as a plain text check (no shot-test infrastructure exists for this rail, see docs/decisions/launchpadRailEdgeBulge.md). */
class LaunchpadRailShapeWiringTest {
    private fun repoRoot(): File {
        var d: File? = File(System.getProperty("user.dir")).absoluteFile
        while (d != null && !File(d, "settings.gradle.kts").exists()) d = d.parentFile
        return requireNotNull(d) { "settings.gradle.kts not found above ${System.getProperty("user.dir")}" }
    }

    @Test fun W84_theRailUsesTheDeeperBulgeAndNearOpaqueFill() {
        val src = File(repoRoot(), "feature-launchpad/src/main/kotlin/com/bos/sphere/ui/Launchpad.kt").readText()
        val fnStart = src.indexOf("fun LaunchpadRail(")
        assertTrue("fun LaunchpadRail( exists", fnStart >= 0)
        val body = src.substring(fnStart, src.indexOf("\n}\n", fnStart).let { if (it < 0) src.length else it })
        assertTrue("uses a deeper flare than W69's original subtle corner (14f/8f)", body.contains("EdgeBulgeShape(flare = 32f, corner = 18f)"))
        assertTrue("fill is near-opaque, not the old 70%-alpha translucency", body.contains("Color(0xE60B0D14)"))
    }

    /**
     * W86 (owner device screenshot: the top icons were cropped) - 50dp of reach narrows the shape's tips enough
     * that the first/last icons, only 10dp in, fell inside the curve and got clipped. The bulge is decorative
     * framing, drawn as a background fill, never a clip on the icon content.
     */
    @Test fun W86_theBulgeIsABackgroundNotAClipOnTheIconContent() {
        val src = File(repoRoot(), "feature-launchpad/src/main/kotlin/com/bos/sphere/ui/Launchpad.kt").readText()
        val fnStart = src.indexOf("fun LaunchpadRail(")
        assertTrue("fun LaunchpadRail( exists", fnStart >= 0)
        val body = src.substring(fnStart, src.indexOf("\n}\n", fnStart).let { if (it < 0) src.length else it })
        assertTrue(
            "the rail's EdgeBulgeShape is a background fill, not a .clip() on the Column (clipping chops the first/last icons)",
            !body.contains(".clip(EdgeBulgeShape"),
        )
        assertTrue(
            "the bulge shape is painted via background(color, shape)",
            body.contains(".background(") && body.contains("Color(0xE60B0D14)"),
        )
        // W88 (edgePeekStyle): the shape itself now branches on peekStyle (Peek draws a flat panel instead), so the
        // fill colour and the Notch-mode EdgeBulgeShape tuning are checked separately rather than as one contiguous
        // literal.
        assertTrue(
            "Notch mode still uses the tuned EdgeBulgeShape(flare = 32f, corner = 18f)",
            body.contains("EdgeBulgeShape(flare = 32f, corner = 18f)"),
        )
    }
}
