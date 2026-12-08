package com.bos.sphere.feature.grid

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.bos.sphere.core.design.L10n
import com.bos.sphere.core.signals.AndroidBatterySource
import com.bos.sphere.core.signals.AndroidSignalSource
import com.bos.sphere.core.signals.BatterySource
import com.bos.sphere.core.signals.BatteryState
import com.bos.sphere.core.signals.ComicAlertLogic
import com.bos.sphere.core.signals.ComicCause
import com.bos.sphere.core.signals.SignalState

/** Tests inject a fixed [BatterySource]; null = the phone's real battery. Mirrors [LocalSignalSource]. */
internal val LocalBatterySource = androidx.compose.runtime.staticCompositionLocalOf<BatterySource?> { null }

/** Live battery + signal, combined into one [ComicCause]; collected only while [wanted] and the host is started. */
@Composable
internal fun rememberComicCause(wanted: Boolean): State<ComicCause> {
    val context = LocalContext.current
    val injectedBattery = LocalBatterySource.current
    val injectedSignal = LocalSignalSource.current
    val battery = remember { mutableStateOf<BatteryState?>(null) }
    val signal = remember { mutableStateOf<SignalState?>(null) }
    val owner = LocalLifecycleOwner.current
    androidx.compose.runtime.LaunchedEffect(wanted, injectedBattery, owner) {
        if (!wanted) return@LaunchedEffect
        val source = injectedBattery ?: AndroidBatterySource(context)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { source.states().collect { battery.value = it } }
    }
    androidx.compose.runtime.LaunchedEffect(wanted, injectedSignal, owner) {
        if (!wanted) return@LaunchedEffect
        val source = injectedSignal ?: AndroidSignalSource(context)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { source.states().collect { signal.value = it } }
    }
    return remember { derivedStateOf { if (wanted) ComicAlertLogic.causeOf(battery.value, signal.value) else ComicCause.None } }
}

/** The ink of each cause: the classic spidey-sense white/charcoal for signal, a warm amber-red for battery, both overlaid for [ComicCause.Both]. */
internal fun comicCauseTint(cause: ComicCause, dark: Boolean): List<Int> = when (cause) {
    ComicCause.None -> emptyList()
    ComicCause.Signal -> listOf(if (dark) 0xFFE8E8EC.toInt() else 0xFF1C1C22.toInt())
    ComicCause.Battery -> listOf(0xFFFF8A3D.toInt())
    ComicCause.Both -> listOf(if (dark) 0xFFE8E8EC.toInt() else 0xFF1C1C22.toInt(), 0xFFFF8A3D.toInt())
}

/** TalkBack line for the live cause change; English, translated by the screen. */
internal fun comicAlertDescription(cause: ComicCause): String? = when (cause) {
    ComicCause.None -> null
    ComicCause.Signal -> L10n.tr("Signal is low")
    ComicCause.Battery -> L10n.tr("Battery is low")
    ComicCause.Both -> L10n.tr("Battery and signal are both low")
}

/**
 * Wave 85 (comicAlert): the owner's "spidey-sense" comic lines, revived from PAL-24/wave 35's retired wallpaper effect as an
 * independent, opt-in layer - on top of the fixed home backdrop, beside [IndicatorLayer], driven by its own live battery and
 * signal reading rather than the single `indicatorMetric` choice. Off entirely unless [on]; draws nothing while neither cause
 * is active. Low signal keeps the original ink tone; low battery is a distinct warm colour, so the two causes read differently
 * even though they share the same line geometry; both at once draws both tints layered.
 */
@Composable
fun ComicAlertLayer(on: Boolean, dark: Boolean, modifier: Modifier = Modifier) {
    if (!on) return
    val cause = rememberComicCause(on)
    val active = rememberRadarActive()
    val reduced = com.bos.sphere.core.design.rememberMotionPrefs().reduced
    val clock = rememberRadarClock(active && cause.value != ComicCause.None, reduced)
    val tints = comicCauseTint(cause.value, dark)
    if (tints.isNotEmpty()) {
        Box(
            modifier.fillMaxSize().clearAndSetSemantics { }.drawWithCache {
                val painters = tints.mapIndexed { i, _ -> ComicPainter(size.width, size.height, density, dark, seed = 0x5EEDL + i) }
                onDrawBehind {
                    val canvas = drawContext.canvas.nativeCanvas
                    val t = if (reduced) 0L else clock.now()
                    for (i in tints.indices) painters[i].draw(canvas, t, reduced, 1f, 1f, tintRgb = tints[i])
                }
            },
        )
    }
    val desc = comicAlertDescription(cause.value)
    if (desc != null) {
        Box(Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = desc })
    }
}
