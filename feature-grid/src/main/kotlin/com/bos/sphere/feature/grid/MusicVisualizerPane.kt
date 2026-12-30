package com.bos.sphere.feature.grid

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bos.sphere.core.data.RadarIntensity
import com.bos.sphere.core.data.VisualizerColours
import com.bos.sphere.core.data.VisualizerSpec
import com.bos.sphere.core.data.VisualizerStyle
import com.bos.sphere.core.design.GrantHooks
import com.bos.sphere.core.design.GrantKind
import com.bos.sphere.core.design.HyleColors
import com.bos.sphere.core.design.L10n
import com.bos.sphere.core.design.SystemPromptGrace
import com.bos.sphere.core.signals.DemoMusicSource

/** The strip at the top of the pane: the chosen visualizer moving to a made-up tune, so that it can be judged with nothing playing. It never listens. */
@Composable
internal fun MusicVisualizerPreview(spec: VisualizerSpec, intensity: RadarIntensity, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black).semantics { contentDescription = L10n.tr("Preview") }) {
        CompositionLocalProvider(LocalMusicSource provides { DemoMusicSource() }) { MusicVisualizer(spec, hear = false, intensity = intensity, dark = true) }
    }
}

/** The Music visualizer's controls: which one, its colours, whether it moves to the sound itself, and the Intensity it shares with the signal wallpapers. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MusicVisualizerEditor(spec: VisualizerSpec, hear: Boolean, intensity: RadarIntensity, onSpec: (VisualizerSpec) -> Unit, onHear: (Boolean) -> Unit, onIntensity: (RadarIntensity) -> Unit) {
    val setHear by rememberUpdatedState(onHear)
    val mayHear = rememberMayHear()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> setHear(granted) }
    Column(Modifier.fillMaxWidth()) {
        FlowRow(maxItemsInEachRow = 3, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            for (s in VisualizerStyle.entries) StyleCard(s, spec.colours, s == spec.style, Modifier.weight(1f)) { onSpec(spec.copy(style = s)) }
        }
        Text(L10n.tr("Colour"), color = HyleColors.Ink, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
        ChipRow(VisualizerColours.entries.toList(), spec.colours, { L10n.tr(it.label) }) { onSpec(spec.copy(colours = it)) }
        Box(Modifier.padding(top = 10.dp).testTag("cfg.visualizerHear")) {
            ToggleRow(L10n.tr("Move to the sound"), hear && mayHear, { on ->
                if (!on || mayHear) onHear(on)
                else GrantHooks.ask(GrantKind.Music) { SystemPromptGrace.markShowing(); runCatching { permission.launch(Manifest.permission.RECORD_AUDIO) } }
            }, hint = L10n.tr("Off: it moves while music plays, without hearing it."))
        }
        Text(L10n.tr("Intensity"), color = HyleColors.Ink, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
        OneUiVisualChoice(RadarIntensity.entries.toList(), intensity, onIntensity, { L10n.tr(it.label) }, { SettingsArtLook.radarIntensity.art(it) }, tag = "cfg.radarIntensity")
    }
}

@Composable
private fun StyleCard(style: VisualizerStyle, colours: VisualizerColours, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val label = L10n.tr(style.label)
    Column(
        modifier.clip(shape).testTag("cfg.visualizer.${style.id}").selectable(selected = selected, role = Role.RadioButton, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(132.dp).clip(shape).background(Color.Black).border(if (selected) 2.dp else 1.dp, if (selected) HyleColors.Violet else Color(0x1FFFFFFF), shape)) {
            MusicVisualizer(VisualizerSpec(style, colours), hear = false, intensity = RadarIntensity.Normal, dark = true, animate = false)
        }
        Text(label, color = if (selected) HyleColors.VioletSoft else HyleColors.InkDim, fontSize = 12.sp, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}
