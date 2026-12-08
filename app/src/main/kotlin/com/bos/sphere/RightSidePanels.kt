package com.bos.sphere

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bos.sphere.core.data.AppEntry
import com.bos.sphere.core.design.HyleColors
import com.bos.sphere.core.design.L10n
import com.bos.sphere.feature.grid.AppIcon
import com.bos.sphere.feature.grid.DrawerFilterBar
import com.bos.sphere.feature.grid.LauncherWidgetHost
import com.bos.sphere.feature.grid.rememberDrawerFilter
import com.bos.sphere.feature.grid.rememberFilteredApps

/**
 * Wave 86 (rightSideKinds): [com.bos.sphere.core.data.RightSide.Widget] - a single widget, full screen, in the same
 * edge-reveal card the Recents panel uses (sliver inset, fade, everything but the content). No close gesture of its
 * own: the shared card (predictive back, edge-drag, the handle) already closes it.
 */
@Composable
fun RightWidgetPanel(
    host: LauncherWidgetHost,
    appWidgetId: Int,
    sliverInsetDp: Dp,
    sliverOnLeft: Boolean,
    modifier: Modifier = Modifier,
    contentAlpha: () -> Float = { 1f },
) {
    Box(modifier.fillMaxSize().background(HyleColors.Background)) {
        com.bos.sphere.feature.grid.HostedWidget(
            host, appWidgetId,
            Modifier.fillMaxSize().safeDrawingPadding()
                .absolutePadding(left = if (sliverOnLeft) sliverInsetDp else 0.dp, right = if (sliverOnLeft) 0.dp else sliverInsetDp)
                .graphicsLayer { alpha = contentAlpha() },
        )
    }
}

/**
 * Wave 86 (rightSideKinds): [com.bos.sphere.core.data.RightSide.Drawer] - every app, filterable by tab and tag
 * ([DrawerFilterBar], built for this but never wired to a screen before now), in the same edge-reveal card.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DrawerPanel(
    apps: List<AppEntry>,
    sliverInsetDp: Dp,
    sliverOnLeft: Boolean,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
    contentAlpha: () -> Float = { 1f },
) {
    val filter = rememberDrawerFilter()
    val filtered = rememberFilteredApps(apps, filter)
    Box(
        modifier.fillMaxSize().background(HyleColors.Background).testTag("drawer.panel")
            .semantics { contentDescription = L10n.tr("App drawer"); paneTitle = L10n.tr("App drawer") },
    ) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding()
                .absolutePadding(left = if (sliverOnLeft) sliverInsetDp else 0.dp, right = if (sliverOnLeft) 0.dp else sliverInsetDp)
                .graphicsLayer { alpha = contentAlpha() },
        ) {
            Text(
                L10n.tr("App drawer"), color = HyleColors.InkBright, fontSize = 22.sp, fontWeight = FontWeight.Light,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 16.dp, end = 16.dp).semantics { heading() },
            )
            DrawerFilterBar(filter)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 72.dp),
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                items(filtered, key = { it.key }) { app ->
                    Column(
                        Modifier.padding(8.dp).combinedClickable(onClick = { onLaunch(app) }, onLongClick = { onMenu(app) }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppIcon(app, size = 48.dp)
                        Text(
                            app.label, color = HyleColors.InkBright, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
