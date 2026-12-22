package com.bos.sphere

import com.asystemofcells.rhythmfeed.RhythmFeedContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rhythm feed (rhythm-feed/1): the three signals Liftoff serves, and what counts as a return to the home screen. */
class RhythmFeedHooksTest {
    @Test fun theThreeSignalsAreValidLiftoffKeysWithLabels() {
        assertEquals(listOf("liftoff.home.returns", "liftoff.launches", "liftoff.searches"), RhythmFeedHooks.SIGNALS.map { it.first })
        RhythmFeedHooks.SIGNALS.forEach { (key, label) ->
            assertTrue(key, RhythmFeedContract.isValidKey(key, "liftoff"))
            assertTrue(key, label.isNotBlank())
        }
    }

    @Test fun theyAreDeviceCountsSummedPerDay() {
        assertTrue(RhythmFeedHooks.CATEGORY in RhythmFeedContract.CATEGORIES)
        assertEquals(RhythmFeedContract.ROLLUP_SUM, RhythmFeedHooks.ROLLUP)
        assertEquals("count", RhythmFeedHooks.UNIT)
    }

    @Test fun aRecreateForAConfigurationChangeIsNotAReturn() {
        assertTrue(RhythmFeedHooks.countsAsReturn(lastStopWasConfigChange = false))
        assertFalse(RhythmFeedHooks.countsAsReturn(lastStopWasConfigChange = true))
    }
}
