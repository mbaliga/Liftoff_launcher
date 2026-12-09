package com.bos.sphere.core.signals

/**
 * Wave 85 (comicAlert): the owner's "spidey-sense" comic lines, as a trigger pure of any drawing - whether low battery,
 * low signal, both or neither, deliberately kept as separate, distinguishable causes (never merged into one generic
 * "something is low" bit) so the layer that draws them can give each its own look.
 */
enum class ComicCause { None, Battery, Signal, Both }

object ComicAlertLogic {
    /** Below this percent (and not charging - a charging phone is not "running low"), the battery cause fires. */
    const val LOW_BATTERY_PERCENT = 15

    /** At or below this signal level (0 = none, 1 = weak), the signal cause fires. */
    const val LOW_SIGNAL_LEVEL = 1

    fun batteryIsLow(b: BatteryState?): Boolean = b != null && !b.charging && b.percent in 0..LOW_BATTERY_PERCENT

    fun signalIsLow(s: SignalState?): Boolean = s != null && s.level <= LOW_SIGNAL_LEVEL

    fun causeOf(battery: BatteryState?, signal: SignalState?): ComicCause {
        val lowBattery = batteryIsLow(battery)
        val lowSignal = signalIsLow(signal)
        return when {
            lowBattery && lowSignal -> ComicCause.Both
            lowBattery -> ComicCause.Battery
            lowSignal -> ComicCause.Signal
            else -> ComicCause.None
        }
    }
}
