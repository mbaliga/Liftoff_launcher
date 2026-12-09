package com.bos.sphere.feature.dock

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wave 62 (owner screenshot, annotated: the first and last icon slots are visibly clipped by the dock's own capsule background). The
 * capsule's percent corner radius (DockCapsuleW60Test) is half the dock's own short-axis size - at the Standard style's resting height
 * (the 52 dp slot plus 10 dp margin on each side = 72 dp), that is a 36 dp radius, far past the 10 dp margin the row's own edge padding
 * used before the capsule shape (a fixed-dp 22/12 dp radius) was tuned around. A slot's own square bounding box - 52 dp wide, sitting
 * only 10 dp from the dock's end - pokes a sliver past the capsule's rounded boundary at its near corner: at the slot's own top (10 dp
 * down from the flat top edge), the capsule's inside boundary needs x >= 11.1 dp, not 10. `DockMagnify.capsuleEdgeClearance` computes the
 * extra margin needed to close that gap; these tests pin its exact geometry and check the result against the real [RoundedCornerShape]
 * the dock actually clips to, not just the formula's own arithmetic repeated.
 */
class DockCapsuleClipW62Test {
    private val density = Density(1f)

    /** Whether the rect [x0, x0+w] x [y0, y0+h] is entirely inside [shape] at [size] - checked only at its four corners, which is
     * enough for a convex rounded-rect clip: if every corner is inside, the whole axis-aligned rect is (the clip boundary never bulges
     * inward of the straight edges between corners). */
    private fun insideAllCorners(shape: RoundedCornerShape, size: Size, x0: Float, y0: Float, w: Float, h: Float): Boolean {
        val r = shape.topStart.toPx(size, density) // all four corners equal (RoundedCornerShape(50))
        // Each rounded corner's own circle is centred r in from BOTH edges at that corner (not at the canvas corner itself).
        val centers = listOf(r to r, size.width - r to r, r to size.height - r, size.width - r to size.height - r)
        fun insideCorner(cx: Float, cy: Float, px: Float, py: Float): Boolean {
            // Only the actual rounded-corner region constrains anything; elsewhere (within r of the flat top/bottom but far enough
            // along the row) any x is fine. A point is in the "forbidden" quadrant only if it is nearer the dock's own end than the
            // corner centre on BOTH axes.
            val nearEndX = if (cx <= size.width / 2f) px < cx else px > cx
            val nearEdgeY = if (cy <= size.height / 2f) py < cy else py > cy
            if (!(nearEndX && nearEdgeY)) return true
            val dx = px - cx; val dy = py - cy
            return dx * dx + dy * dy <= r * r + 0.001f
        }
        val points = listOf(x0 to y0, x0 + w to y0, x0 to y0 + h, x0 + w to y0 + h)
        return points.all { (px, py) -> centers.all { (cx, cy) -> insideCorner(cx, cy, px, py) } }
    }

    @Test fun W62_capsuleEdgeClearanceMatchesTheCornerCirclesOwnGeometry() {
        // r = 36 (crossSize 72), nearOffset = 10: clearance = r - sqrt(r^2 - (r - nearOffset)^2) = 36 - sqrt(1296 - 676) = 36 - sqrt(620).
        val expected = 36f - kotlin.math.sqrt(620f)
        assertEquals(expected, DockMagnify.capsuleEdgeClearance(72f, 10f), 0.01f)
    }

    @Test fun W62_noClearanceNeededOnceTheNearOffsetAlreadyReachesTheCapsulesHalfHeight() {
        assertEquals(0f, DockMagnify.capsuleEdgeClearance(72f, 36f), 0f)
        assertEquals(0f, DockMagnify.capsuleEdgeClearance(72f, 50f), 0f) // past the half-height: still no corner left to clip into
    }

    @Test fun W62_theOldTenDpMarginAloneDidClipTheRestingSlotsSquareCorner() {
        // The exact regression: a slot's bounding box at the Standard style's resting height (slot 52 + base 10 on each side = 72),
        // 52 dp wide, offset only 10 dp from the dock's own end and from its own flat top/bottom - the plain pre-fix margin.
        val shape = RoundedCornerShape(50)
        val size = Size(400f, 72f)
        assertTrue(
            "sanity: the old 10 dp margin alone really did clip the slot's own corner (this is the bug the owner saw)",
            !insideAllCorners(shape, size, x0 = 10f, y0 = 10f, w = 52f, h = 52f),
        )
    }

    @Test fun W62_theFixedMarginKeepsTheRestingSlotFullyInsideTheCapsuleAtEveryEdge() {
        val base = 10f
        val crossSize = DockMagnify.SLOT_DP + 2f * base // 72: the dock's own resting height for the Standard style
        val clearance = DockMagnify.capsuleEdgeClearance(crossSize, base)
        val mainMargin = base + clearance
        val shape = RoundedCornerShape(50)
        val size = Size(400f, crossSize)
        // The leftmost slot (y offset = base, the same cross-axis margin the clearance was computed against).
        assertTrue(
            "the fixed left margin ($mainMargin dp) keeps the first slot's whole box inside the capsule",
            insideAllCorners(shape, size, x0 = mainMargin, y0 = base, w = DockMagnify.SLOT_DP, h = DockMagnify.SLOT_DP),
        )
        // The rightmost slot, mirrored.
        assertTrue(
            "the fixed right margin keeps the last slot's whole box inside the capsule",
            insideAllCorners(shape, size, x0 = size.width - mainMargin - DockMagnify.SLOT_DP, y0 = base, w = DockMagnify.SLOT_DP, h = DockMagnify.SLOT_DP),
        )
    }
}
