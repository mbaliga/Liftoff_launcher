package com.bos.sphere.feature.homewidgets

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Process
import android.os.UserManager
import android.widget.Toast
import com.bos.sphere.core.launch.Bounds
import com.bos.sphere.core.launch.LaunchCaps
import com.bos.sphere.core.launch.LaunchExecutor
import com.bos.sphere.core.launch.LaunchRequest
import com.bos.sphere.core.launch.LaunchTarget
import com.bos.sphere.feature.homewidgets.model.WidgetKind

/**
 * Where a widget tap that opens another app lands. It checks that `LauncherApps` lists the app as
 * launchable now, in its own profile, and starts it through the launch layer (WSP-01). Not exported, no
 * UI: it finishes at once. Its own task affinity keeps Liftoff's home task (when Liftoff isn't the
 * home app) from coming forward in between.
 */
class WidgetTapActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { handle(intent) }
        finish()
    }

    private fun handle(intent: Intent) {
        // The profile a pad or a Needs you row belongs to; Liftoff's own when the tap names none.
        val serial = intent.getLongExtra(EXTRA_USER_SERIAL, -1L)
        val user = if (serial < 0) Process.myUserHandle() else getSystemService(UserManager::class.java)?.getUserForSerialNumber(serial)
        fun listed(pkg: String): List<LauncherActivityInfo> =
            if (user == null || pkg.isEmpty()) emptyList() else runCatching { getSystemService(LauncherApps::class.java).getActivityList(pkg, user) }.getOrDefault(emptyList())
        when (intent.action) {
            ACTION_LAUNCH_APP -> {
                val cn = intent.getStringExtra(EXTRA_COMPONENT)?.let { ComponentName.unflattenFromString(it) } ?: return
                val app = listed(cn.packageName).firstOrNull { it.componentName == cn }
                if (app == null || !launch(app, intent)) {
                    Toast.makeText(this, R.string.hw_app_unavailable, Toast.LENGTH_SHORT).show()
                    HomeWidgets.refresh(this, WidgetKind.PADS)
                }
            }
            ACTION_LAUNCH_PACKAGE -> {
                val app = listed(intent.getStringExtra(EXTRA_PACKAGE).orEmpty()).firstOrNull()
                // No launcher entry (a system component, or gone): Comms lists it instead.
                if (app == null || !launch(app, intent)) HomeWidgets.homeIntent(this, comms = true)?.let(::startActivity)
            }
        }
    }

    private fun launch(app: LauncherActivityInfo, from: Intent): Boolean {
        val source = from.sourceBounds?.takeIf { !it.isEmpty }?.let { Bounds(it.left, it.top, it.right, it.bottom) }
        return LaunchExecutor(this, caps = { LaunchCaps(setOf(0), setOf(0), boundsHonoured = false, adjacentSupported = null) }, userFor = { app.user })
            .launch(LaunchRequest(LaunchTarget(app.componentName.packageName, app.componentName.className), source = source)).started
    }

    internal companion object {
        const val ACTION_LAUNCH_APP = "com.bos.sphere.homewidgets.LAUNCH_APP"
        const val ACTION_LAUNCH_PACKAGE = "com.bos.sphere.homewidgets.LAUNCH_PACKAGE"
        const val EXTRA_COMPONENT = "component"
        const val EXTRA_USER_SERIAL = "userSerial"
        const val EXTRA_PACKAGE = "package"
    }
}
