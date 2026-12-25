package com.bos.sphere

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.bos.sphere.core.design.SystemPromptGrace
import com.bos.sphere.core.design.SystemPromptTiming

/**
 * Helpers for the "set as default launcher" flow (build brief §3, onboarding step 1 — the only
 * mandatory permission). Prefers the modern [RoleManager.ROLE_HOME] request and falls back to
 * the system home-settings screen on devices/SKUs where the role request isn't honoured.
 */
object DefaultLauncher {

    /** True if this app is currently the resolved home (default) launcher. */
    fun isDefault(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(
            intent,
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        return resolved?.activityInfo?.packageName == context.packageName
    }

    /**
     * Returns an intent that asks the user to make this app the home launcher, or null if the
     * role is unavailable / already held (caller can then fall back to [openHomeSettings]).
     * It only works when started for a result: Android's prompt reads the caller from the calling activity and closes itself
     * at once when there is none, as with a plain `startActivity` or a new task. Use [rememberDefaultHomeRequest].
     */
    fun requestRoleIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
        if (!roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) return null
        if (roleManager.isRoleHeld(RoleManager.ROLE_HOME)) return null
        return roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
    }

    /** The system pages where a home app can be chosen, best first: some builds leave out the first, a few the second. */
    fun homeSettingsIntents(): List<Intent> =
        listOf(Settings.ACTION_HOME_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS)
            .map { Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    /** Opens the first of [homeSettingsIntents] this device has. */
    fun openHomeSettings(context: Context) {
        homeSettingsIntents().any { i -> runCatching { context.startActivity(i) }.isSuccess }
    }
}

/**
 * The action behind every "make Liftoff the home app" button (first run, the hint on the home, Finish setup, Access and privacy).
 * It shows Android's own prompt, and opens the system's Home app page when there is no prompt to show: the role is not offered,
 * or Android has stopped asking after two refusals and answers "no" by itself.
 */
@Composable
fun rememberDefaultHomeRequest(): () -> Unit {
    val context = LocalContext.current
    val askedAt = remember { longArrayOf(0L) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        SystemPromptGrace.markReturned()
        val elapsed = SystemClock.elapsedRealtime() - askedAt[0]
        if (SystemPromptTiming.answeredWithoutADialog(DefaultLauncher.isDefault(context), elapsed)) DefaultLauncher.openHomeSettings(context)
    }
    return remember(launcher, context) {
        fun ask() {
            val role = DefaultLauncher.requestRoleIntent(context)
            if (role == null) { DefaultLauncher.openHomeSettings(context); return }
            askedAt[0] = SystemClock.elapsedRealtime()
            SystemPromptGrace.markShowing()
            runCatching { launcher.launch(role) }.onFailure { SystemPromptGrace.clear(); DefaultLauncher.openHomeSettings(context) }
        }
        ::ask
    }
}
