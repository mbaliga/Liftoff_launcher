package com.bos.sphere.feature.grid

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.bos.sphere.core.data.Concentration
import com.bos.sphere.core.data.ConcentrationSource
import com.bos.sphere.core.data.EbbflowSource
import com.bos.sphere.core.data.openEbbflow
import com.bos.sphere.core.design.HyleColors
import com.bos.sphere.core.design.L10n

/** Tests put a [com.bos.sphere.core.data.FixedConcentrationSource] here. */
internal val LocalConcentrationSource = staticCompositionLocalOf<ConcentrationSource?> { null }

/** ebbflowNow: what Ebbflow says now, and the way to its page where Liftoff is switched on. Listens only while it is on screen. */
@Composable
fun EbbflowPane() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val injected = LocalConcentrationSource.current
    var now by remember { mutableStateOf<Concentration?>(null) }
    LaunchedEffect(injected, owner) {
        val source = injected ?: EbbflowSource(context)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { source.readings().collect { now = it } }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        now?.let { c ->
            Text(L10n.tr(c.words), color = HyleColors.Ink, fontSize = 15.sp)
            if (c.sample) Text(L10n.tr("Sample data"), color = HyleColors.InkDim, fontSize = 12.sp)
        }
        Text(L10n.tr("A guess from your headset. With no reading, everything looks as you set it."), color = HyleColors.InkDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        if (now != null && now != Concentration.Missing) TextButtonPill(L10n.tr("Open Ebbflow")) { openEbbflow(context) }
    }
}

/** A made-up headset never passes for a person's own reading: while one drives the home, the home says so. */
@Composable
fun SampleMark(on: Boolean) {
    if (!on) return
    Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.BottomCenter) {
        Text(L10n.tr("Sample data"), color = HyleColors.InkDim, fontSize = 11.sp, modifier = Modifier.padding(bottom = 6.dp))
    }
}
