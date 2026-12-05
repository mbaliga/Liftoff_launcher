package com.bos.sphere.feature.sphere

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM. [SphereState] owns the coverflow's scrub math; no composition needed to exercise it. */
class SphereStateTest {

    @Test fun nearestIndexSnapsToClosestColumnAndClampsToRange() {
        val state = SphereState(itemCount = 10)
        state.position = 3.4f
        assertEquals(3, state.nearestIndex())
        state.position = -5f
        assertEquals(0, state.nearestIndex())
        state.position = 50f
        assertEquals(state.maxIndex, state.nearestIndex())
    }

    @Test fun rowSplitMapsIndexToRowAndColumn() {
        val state = SphereState(itemCount = 6, rows = 2)
        assertEquals(3, state.columnCount)
        assertEquals(0, state.columnOf(0)); assertEquals(0, state.rowOf(0))
        assertEquals(0, state.columnOf(1)); assertEquals(1, state.rowOf(1))
        assertEquals(2, state.columnOf(5)); assertEquals(1, state.rowOf(5))
    }

    /**
     * Shrinking the catalog (an app gets uninstalled) while scrolled near the old end must not
     * leave [position] stranded beyond the new [SphereState.maxPosition]: every tile's
     * offset-from-focus would then exceed the on-surface cutoff in [SphereState.transformFor]
     * and the whole coverflow would render blank until the user happened to drag it back in.
     */
    @Test fun shrinkingItemCountReclampsPositionSoTilesStayOnSurface() {
        val state = SphereState(itemCount = 10)
        state.position = 9f // focused on the last column

        state.itemCount = 3 // uninstall apps down to 3 — maxIndex is now 2

        assertTrue(
            "position $state.position should be clamped to maxPosition ${state.maxPosition}",
            state.position <= state.maxPosition,
        )
        // The focused (nearest) column must actually be on-surface after the clamp.
        val focusedTransform = state.transformFor(state.nearestIndex())
        assertTrue("the focused tile must still be visible after the catalog shrinks", focusedTransform.visible)
    }

    @Test fun growingItemCountDoesNotDisturbAnInRangePosition() {
        val state = SphereState(itemCount = 3)
        state.position = 1f
        state.itemCount = 10
        assertEquals(1f, state.position, 0f)
    }
}
