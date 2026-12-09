package com.bos.sphere.core.signals

import org.junit.Assert.assertEquals
import org.junit.Test

/** Wave 85 (comicAlert): low battery and low signal are separate, distinguishable causes, never merged into one bit. */
class ComicAlertLogicW85Test {
    private fun bat(pct: Int, charging: Boolean = false) = BatteryState(pct, charging)
    private fun sig(level: Int) = SignalState.forced(level)

    @Test fun W85_batteryAloneIsTheBatteryCause() {
        assertEquals(ComicCause.Battery, ComicAlertLogic.causeOf(bat(14), sig(4)))
        assertEquals(ComicCause.Battery, ComicAlertLogic.causeOf(bat(0), sig(3)))
    }

    @Test fun W85_signalAloneIsTheSignalCause() {
        assertEquals(ComicCause.Signal, ComicAlertLogic.causeOf(bat(80), SignalState.NoSignal))
        assertEquals(ComicCause.Signal, ComicAlertLogic.causeOf(bat(80), sig(1)))
    }

    @Test fun W85_bothLowAtOnceIsItsOwnCauseNotEitherOne() {
        assertEquals(ComicCause.Both, ComicAlertLogic.causeOf(bat(5), sig(0)))
    }

    @Test fun W85_neitherLowIsNone() {
        assertEquals(ComicCause.None, ComicAlertLogic.causeOf(bat(80), sig(4)))
        assertEquals(ComicCause.None, ComicAlertLogic.causeOf(null, null))
    }

    @Test fun W85_atTheThresholdIsLowJustPastItIsNot() {
        assertEquals(ComicCause.Battery, ComicAlertLogic.causeOf(bat(ComicAlertLogic.LOW_BATTERY_PERCENT), sig(4)))
        assertEquals(ComicCause.None, ComicAlertLogic.causeOf(bat(ComicAlertLogic.LOW_BATTERY_PERCENT + 1), sig(4)))
        assertEquals(ComicCause.Signal, ComicAlertLogic.causeOf(bat(80), sig(ComicAlertLogic.LOW_SIGNAL_LEVEL)))
        assertEquals(ComicCause.None, ComicAlertLogic.causeOf(bat(80), sig(ComicAlertLogic.LOW_SIGNAL_LEVEL + 1)))
    }

    @Test fun W85_aChargingPhoneIsNeverTheBatteryCauseEvenAtOnePercent() {
        assertEquals(ComicCause.None, ComicAlertLogic.causeOf(bat(1, charging = true), sig(4)))
        assertEquals(ComicCause.Signal, ComicAlertLogic.causeOf(bat(1, charging = true), sig(0)))
    }

    @Test fun W85_unknownBatteryPercentNeverFires() {
        assertEquals(ComicCause.None, ComicAlertLogic.causeOf(bat(-1), sig(4)))
    }
}
