package com.bos.sphere

import android.app.Activity
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.bos.sphere.core.design.SystemPromptGrace
import com.bos.sphere.feature.grid.rememberSystemPermission
import java.io.File
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** CFG-06, CFG-07: the "make it the home app" button and the permission buttons always lead somewhere, on the first ask and after refusals. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SystemRequestsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun setUp() = SystemPromptGrace.clear()
    @After fun tearDown() = SystemPromptGrace.clear()

    private val shadow get() = shadowOf(rule.activity)

    /** The phone as it is when someone presses the button: a second home app, and that one is the default. Alone, Liftoff would already be it. */
    @Suppress("DEPRECATION")
    private fun anotherHomeIsChosen() {
        val pm = rule.activity.packageManager
        val other = ComponentName("com.example.home", "com.example.home.Main")
        val home = IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME); addCategory(Intent.CATEGORY_DEFAULT) }
        shadowOf(pm).addActivityIfNotPresent(other)
        shadowOf(pm).addIntentFilterForActivity(other, home)
        pm.addPreferredActivity(home, IntentFilter.MATCH_CATEGORY_EMPTY, arrayOf(other), other)
        assertFalse(DefaultLauncher.isDefault(rule.activity))
    }

    private fun homeButton(roleOffered: Boolean) {
        val roles = shadowOf(rule.activity.getSystemService(RoleManager::class.java))
        if (roleOffered) roles.addAvailableRole(RoleManager.ROLE_HOME)
        anotherHomeIsChosen()
        rule.setContent {
            val ask = rememberDefaultHomeRequest()
            Text("Make it home", modifier = Modifier.clickable(onClick = ask))
        }
        rule.onNodeWithText("Make it home").performClick()
        rule.waitForIdle()
    }

    /** The role prompt, taken off both of the shadow's lists (it keeps a start for a result on each), so the next one is what came after it. */
    private fun askedForTheRole() = shadow.nextStartedActivityForResult.also { assertEquals("android.app.role.action.REQUEST_ROLE", shadow.nextStartedActivity?.action) }

    /** Android's role prompt closes itself at once unless it is started for a result: it identifies the app by the calling activity. */
    @Test fun CFG_06_theHomeRoleIsAskedForAResultFromThisActivity() {
        homeButton(roleOffered = true)
        val started = shadow.nextStartedActivityForResult
        assertNotNull(started)
        assertEquals("android.app.role.action.REQUEST_ROLE", started.intent.action)
        assertTrue("started for a result", started.requestCode >= 0)
        assertEquals("not in a new task, which would lose the result and the caller", 0, started.intent.flags and android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        assertTrue("the prompt's return is not a Home press", SystemPromptGrace.consume())
    }

    @Test fun CFG_06_whenAndroidRefusesWithoutAskingTheHomeAppPageOpens() {
        homeButton(roleOffered = true)
        val started = askedForTheRole()
        shadow.receiveResult(started.intent, Activity.RESULT_CANCELED, null)
        rule.waitForIdle()
        assertEquals(Settings.ACTION_HOME_SETTINGS, shadow.nextStartedActivity?.action)
    }

    @Test fun CFG_06_aPersonWhoSaysNoIsLeftWhereTheyWere() {
        homeButton(roleOffered = true)
        val started = askedForTheRole()
        ShadowSystemClock.advanceBy(Duration.ofSeconds(4))
        shadow.receiveResult(started.intent, Activity.RESULT_CANCELED, null)
        rule.waitForIdle()
        assertNull(shadow.nextStartedActivity)
    }

    @Test fun CFG_06_withoutTheRoleTheHomeAppPageOpensDirectly() {
        homeButton(roleOffered = false)
        assertEquals(Settings.ACTION_HOME_SETTINGS, shadow.nextStartedActivity?.action)
    }

    private val answers = ArrayList<Boolean>()

    private fun contactsButton() {
        rule.setContent {
            val ask = rememberSystemPermission(android.Manifest.permission.READ_CONTACTS) { answers += it }
            Text("Allow contacts", modifier = Modifier.clickable(onClick = ask))
        }
        rule.onNodeWithText("Allow contacts").performClick()
        rule.waitForIdle()
    }

    private fun answer(result: Int) {
        val asked = shadow.lastRequestedPermission
        assertEquals(listOf(android.Manifest.permission.READ_CONTACTS), asked.requestedPermissions.toList())
        shadow.clearNextStartedActivities()
        rule.runOnUiThread { rule.activity.onRequestPermissionsResult(asked.requestCode, asked.requestedPermissions, intArrayOf(result)) }
        rule.waitForIdle()
    }

    @Test fun CFG_07_aPermissionAndroidNoLongerAsksForOpensLiftoffsOwnSettingsPage() {
        contactsButton()
        answer(PackageManager.PERMISSION_DENIED)
        assertEquals(listOf(false), answers)
        val opened = shadow.nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened?.action)
        assertEquals("package:" + rule.activity.packageName, opened?.data.toString())
    }

    @Test fun CFG_07_aRefusalByAPersonOpensNothing() {
        contactsButton()
        ShadowSystemClock.advanceBy(Duration.ofSeconds(3))
        answer(PackageManager.PERMISSION_DENIED)
        assertEquals(listOf(false), answers)
        assertNull(shadow.nextStartedActivity)
        assertTrue("the prompt's return is not a Home press", SystemPromptGrace.consume())
    }

    @Test fun CFG_07_everyRuntimePermissionGoesThroughTheOneRequest() {
        val offenders = listOf("app", "feature-grid", "feature-launchpad", "feature-dock", "feature-desktop", "feature-search")
            .flatMap { m -> File("../$m/src/main").walkTopDown().filter { it.extension == "kt" && it.name != "SystemPermission.kt" }.toList() }
            .filter { it.readText().contains("RequestPermission()") || it.readText().contains("RequestMultiplePermissions()") }
            .map { it.name }
        assertEquals("ask with rememberSystemPermission", emptyList<String>(), offenders)
    }

    /** The shared crash screen handles Back with onBackPressed, which Android 16 no longer calls for an app targeting it unless the activity opts out. */
    @Test fun NFR_19_theCrashScreenStillGetsItsBackPress() {
        val library = File("../crash-recovery/src/main/java/dev/aarso/crashrecovery/CrashRecoveryActivity.kt").readText()
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val optedOut = Regex("""<activity\s+android:name="dev\.aarso\.crashrecovery\.CrashRecoveryActivity"\s+android:enableOnBackInvokedCallback="false"""").containsMatchIn(manifest)
        assertEquals("opt out exactly while the library still overrides onBackPressed", library.contains("override fun onBackPressed()"), optedOut)
        assertFalse("the home itself stays on predictive back", Regex("""<activity\s+android:name="\.MainActivity"[^>]*enableOnBackInvokedCallback="false"""").containsMatchIn(manifest))
    }

    /** The gestures' notification permission is asked once per time they are turned on, not at every start of the launcher. */
    @Test fun CFG_07_theMotionNotificationIsAskedOncePerSwitchOn() {
        val c = rule.activity
        MotionNotificationAsk.reset(c)
        assertTrue(MotionNotificationAsk.due(c))
        MotionNotificationAsk.asked(c)
        assertFalse(MotionNotificationAsk.due(c))
        MotionNotificationAsk.reset(c)
        assertTrue("turned off and on again: asked again", MotionNotificationAsk.due(c))
    }
}
