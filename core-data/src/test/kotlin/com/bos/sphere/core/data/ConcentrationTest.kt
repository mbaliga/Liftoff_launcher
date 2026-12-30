package com.bos.sphere.core.data

import com.asystemofcells.rhythmnow.RhythmNow
import com.asystemofcells.rhythmnow.RhythmNowContract as C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ebbflowNow: Ebbflow's reading colours something or does nothing; it never warns. */
class ConcentrationTest {
    private val p = LauncherPrefs()
    private fun colour(r: IndicatorReading) = IndicatorColors.forMetric(IndicatorMetric.Concentration, r, p.indicatorLow, p.indicatorMid, p.indicatorHigh, p.indicatorIdle)

    @Test fun aReadingKeepsItsLevelItsWordAndItsSampleMark() {
        val c = Concentration.of(RhythmNow.of(C.STATE_CONCENTRATING, 88, "", 0L, 5000L, true, "own-rest/1"))
        assertEquals(Concentration(0.88f, "Concentrating", true), c)
        assertEquals(ReadingKind.Live, c.reading().kind); assertTrue(c.reading().sample)
    }

    @Test fun noReadingIsStillAndNeutralWhateverTheReason() {
        for (why in listOf(C.WHY_OFF, C.WHY_UNTAUGHT, C.WHY_SETTLING, C.WHY_SIGNAL, C.WHY_NOT_ALLOWED, C.WHY_MISSING, C.WHY_STOPPED, "something new")) {
            val c = Concentration.of(RhythmNow.unknown(why, false))
            assertNull(why, c.level); assertTrue(why, c.words.isNotEmpty())
            assertEquals(why, ReadingKind.Idle, c.reading().kind); assertEquals(why, p.indicatorIdle, colour(c.reading()))
        }
    }

    @Test fun restingIsNeverAnAlarm() {
        for (i in 0..100 step 5) {
            val r = Concentration(i / 100f, "").reading()
            val s = IndicatorSeverity.of(IndicatorMetric.Concentration, r)
            assertFalse("$i", s.active || s.urgent)
        }
        assertEquals("rest is the idle colour, not the low one", p.indicatorIdle, colour(Concentration(0f, "").reading()))
        assertEquals(p.indicatorHigh, colour(Concentration(1f, "").reading()))
    }

    @Test fun signalAndBatteryKeepTheirRamp() {
        for (m in listOf(IndicatorMetric.Signal, IndicatorMetric.Battery)) for (v in listOf(0f, .3f, 1f)) {
            val r = IndicatorReading(ReadingKind.Live, v, "")
            assertEquals(IndicatorColors.argb(r, p.indicatorLow, p.indicatorMid, p.indicatorHigh, p.indicatorIdle, false), IndicatorColors.forMetric(m, r, p.indicatorLow, p.indicatorMid, p.indicatorHigh, p.indicatorIdle))
        }
    }

    @Test fun nothingFollowsEbbflowUntilItIsChosen() {
        assertEquals(IndicatorMetric.Signal, p.indicatorMetric); assertFalse(p.radarBrightnessSource.concentration)
    }
}
