package com.bos.sphere

import android.app.Notification
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.bos.sphere.core.data.HubNotification
import com.bos.sphere.core.data.NotificationProvider
import com.bos.sphere.core.data.SphereNotificationListener
import com.bos.sphere.core.design.L10n
import com.bos.sphere.core.design.SphereTheme
import com.bos.sphere.ui.HubPanel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The pull-down notification Hub's "Dismiss" button (HubPanel.kt) must dismiss the notification in the system, the same as the
 * word means everywhere else it is used (Comms/Launchpad calls `NotificationProvider.dismiss`, STR-02). Before the fix it only
 * removed the row from a local, unkeyed `remember` set, so the "dismissed" notification was never cancelled in the system and
 * came back the very next time the Hub panel was opened (HubPanel is disposed and recreated whenever `hubFraction` returns to 0).
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h800dp-xhdpi", sdk = [35])
class HubPanelDismissTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun tearDown() { NotificationProvider.publishForTest(emptyList()) }

    @Test fun HOM_dismissInTheHubShadeAlsoCancelsTheRealNotification() {
        // A real bound listener, exactly as the running app binds one (SphereNotificationListener.onCreate), so
        // NotificationProvider.dismiss has something real to call cancelNotification on.
        val controller = Robolectric.buildService(SphereNotificationListener::class.java).create()
        val listener = controller.get()
        val notification = Notification.Builder(rule.activity, "c").setSmallIcon(android.R.drawable.sym_def_app_icon).build()
        val key = org.robolectric.Shadows.shadowOf(listener).addActiveNotification("demo.pkg", 1, notification)
        assertTrue("the fake active notification was registered", listener.activeNotifications.any { it.key == key })

        android.provider.Settings.Secure.putString(rule.activity.contentResolver, "enabled_notification_listeners", "${rule.activity.packageName}/${SphereNotificationListener::class.java.name}")
        NotificationProvider.publishForTest(listOf(HubNotification(id = key, key = key, source = "Chat", title = "Hi", summary = "Body", timestamp = 1L, packageName = "demo.pkg", appLabel = "Chat")))

        rule.setContent { SphereTheme { HubPanel(fraction = 1f) } }
        rule.waitForIdle()

        rule.onNodeWithText(L10n.tr("Dismiss")).performClick()
        rule.waitForIdle()

        assertEquals("the notification is gone from the real listener's active list", emptyList<String>(), listener.activeNotifications.map { it.key })
        assertTrue(
            "dismissing from the Hub also marks it read, same as Comms' own Dismiss (W32)",
            key in com.bos.sphere.core.data.LaunchpadSettings.readKeys.value,
        )
    }
}
