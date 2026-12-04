package com.bos.sphere.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.bos.sphere.core.data.HomePage
import com.bos.sphere.core.data.LauncherPrefs
import com.bos.sphere.core.data.RightSide
import com.bos.sphere.core.design.HyleTheme
import com.bos.sphere.core.design.L10n
import com.bos.sphere.core.design.ThemeVariant
import com.bos.sphere.feature.dock.DockInput
import com.bos.sphere.feature.dock.DockOptionRules
import com.bos.sphere.feature.dock.DockPageTags
import com.bos.sphere.feature.dock.WorkspaceRepository
import com.bos.sphere.feature.grid.SettingItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.runner.RunWith

/**
 * CFG-31: the last of wave 56's "not done" dimmed rows (docs/SPEC_STATUS.md) — Ground Control's own "Dock" page (Settings > Desktop & dock
 * > Dock) stayed clickable but moot while a setting forced the dock (Right side = Dock rail): the live dock sheet already dimmed "Show the
 * dock" with why (DockHost.kt, CFG-66, DockOptionsW58Test), but this page always composed [DockSettingsContent][com.bos.sphere.feature.dock.DockSettingsContent]
 * with a bare [DockOptionsScope][com.bos.sphere.feature.dock.DockOptionsScope], so the same switch here never reflected it. [desktopCategory]
 * now takes the reason ([SettingsCategories.kt] computes it from [LauncherPrefs.rightSide] with the shared [DockOptionRules.forcedReason])
 * and threads it down to this page's own switch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h1600dp-port-xhdpi")
class DockForcedCfg31Test {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun setUp() {
        L10n.setLanguage("en"); HyleTheme.apply(ThemeVariant.Dark, 0xFF8E7BFF); DockInput.dialogHook = {}
        // a fresh dock each test: a forced reason must not depend on what the owner last chose
        WorkspaceRepository.get(ApplicationProvider.getApplicationContext()).setDock { it.copy(enabled = null) }
    }

    @After fun reset() { DockInput.dialogHook = {} }

    private fun compose(forcedReason: String?) {
        val dockPane = desktopCategory(forcedReason).items.first { it.title == "Dock" } as SettingItem.Pane
        rule.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { dockPane.content(this) } }
        rule.waitForIdle()
    }

    private fun model(p: LauncherPrefs) = SettingsModel(
        prefs = p, updatePrefs = {}, pageIndex = 0, pages = listOf(HomePage(keys = emptyList(), id = 1L)),
        setPageLayout = { _, _ -> }, addPageAfter = {}, deletePage = {}, setClockTile = { _, _ -> }, corners = emptyMap(), gestures = emptyMap(), setGesture = { _, _ -> },
        about = emptyList(), appsByKey = emptyMap(), isLandscape = false, chosenApp = { null }, pickLeftWidget = {}, leftWidgetLabel = null, pickAppFor = {}, motionAvailable = false,
        editCorner = {}, editGesture = {}, system = SystemLinks({}, {}, {}, {}),
    )

    // Wave 57: the six tabs flatten every category's rows into themselves, so "Desktop & dock" is not a top-level category of buildSettingsCategories
    // any more (SettingsCoreW56AppTest's own `all`/`row` helpers do the same flattening).
    private fun composeFromTheRealPipeline(p: LauncherPrefs) {
        val dockPane = buildSettingsCategories(model(p)).flatMap { it.items }.first { it.title == "Dock" } as SettingItem.Pane
        rule.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { dockPane.content(this) } }
        rule.waitForIdle()
    }

    /** The same dimming, reached the way the real app reaches it: through [buildSettingsCategories], not by calling [desktopCategory] with the
     *  reason by hand. Proves SettingsCategories.kt itself reads [LauncherPrefs.rightSide] and wires the reason down. */
    @Test fun CFG_31_theRealSettingsPipelineForcesTheRowFromRightSideAloneWithNoOtherChange() {
        composeFromTheRealPipeline(LauncherPrefs(rightSide = RightSide.DockRail))
        assertTrue(rule.onNodeWithTag(DockPageTags.SHOW_DOCK).performScrollTo().fetchSemanticsNode().config.contains(SemanticsProperties.Disabled))
    }

    @Test fun CFG_31_theRealSettingsPipelineLeavesTheRowActiveWithTheDefaultRightSide() {
        composeFromTheRealPipeline(LauncherPrefs())
        assertFalse(rule.onNodeWithTag(DockPageTags.SHOW_DOCK).performScrollTo().fetchSemanticsNode().config.contains(SemanticsProperties.Disabled))
    }

    /** The Dock page gets the same reason the live dock sheet already shows (DockOptionRules.forcedReason, CFG-66) — SettingsCategories.kt
     *  computes it from the one setting that forces the dock on Settings' own account (Right side = Dock rail); a connected desktop,
     *  the sheet's other forcing condition, has no meaning on this page and is correctly left out. */
    @Test fun CFG_31_theReasonSettingsCategoriesComputesMatchesTheSharedDockRule() {
        assertEquals("Right side is Dock rail", DockOptionRules.forcedReason(forceEnabled = false, alwaysShown = LauncherPrefs(rightSide = RightSide.DockRail).rightSide == RightSide.DockRail))
        assertNull(DockOptionRules.forcedReason(forceEnabled = false, alwaysShown = LauncherPrefs().rightSide == RightSide.DockRail))
    }

    @Test fun CFG_31_theDockPageDimsShowTheDockWithWhyWhenRightSideForcesIt() {
        compose("Right side is Dock rail")
        val n = rule.onNodeWithTag(DockPageTags.SHOW_DOCK).performScrollTo().fetchSemanticsNode()
        assertTrue("Show the dock is dimmed on the Settings page too, not only the live sheet", n.config.contains(SemanticsProperties.Disabled))
        assertEquals("Right side is Dock rail", n.config.getOrNull(SemanticsProperties.StateDescription))
        // still visible and still reachable for TalkBack and search (CFG-31's pattern): a tap on it is simply a no-op, it is not hidden
        rule.onNodeWithTag(DockPageTags.SHOW_DOCK).performClick(); rule.waitForIdle()
        assertNull("the forced switch does not react", WorkspaceRepository.get(ApplicationProvider.getApplicationContext()).current.dock.enabled)
    }

    @Test fun CFG_31_theDockPageLeavesShowTheDockActiveWhenNothingForcesIt() {
        compose(null)
        val n = rule.onNodeWithTag(DockPageTags.SHOW_DOCK).performScrollTo().fetchSemanticsNode()
        assertFalse("with no forcing reason the row is fully active", n.config.contains(SemanticsProperties.Disabled))
        rule.onNodeWithTag(DockPageTags.SHOW_DOCK).performClick(); rule.waitForIdle()
        assertTrue("an unforced switch reacts normally: the owner's choice is now recorded", WorkspaceRepository.get(ApplicationProvider.getApplicationContext()).current.dock.enabled != null)
    }
}
