package com.bos.sphere.feature.grid

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.bos.sphere.core.design.SystemPromptGrace
import com.bos.sphere.core.design.SystemPromptTiming

/**
 * The one way the launcher asks for a runtime permission (CFG-07; the explanation comes before this, see GrantHooks). Two things
 * a plain launcher gets wrong on a home app are handled here: the system prompt's return must not count as a Home press
 * ([SystemPromptGrace]), and after two refusals Android answers "no" without showing anything, which made the button look
 * dead; [openSettingsWhenBlocked] then opens Liftoff's own page in Android's settings, where the permission can still be allowed.
 */
@Composable
fun rememberSystemPermission(permission: String, openSettingsWhenBlocked: Boolean = true, onResult: (granted: Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onResult)
    val askedAt = remember { longArrayOf(0L) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        SystemPromptGrace.markReturned()
        val blocked = SystemPromptTiming.answeredWithoutADialog(granted, SystemClock.elapsedRealtime() - askedAt[0])
        latest(granted)
        if (blocked && openSettingsWhenBlocked) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
    return remember(launcher, permission) {
        fun ask() {
            askedAt[0] = SystemClock.elapsedRealtime()
            SystemPromptGrace.markShowing()
            // A launcher whose screen closed meanwhile is unregistered; that is not a crash.
            runCatching { launcher.launch(permission) }.onFailure { SystemPromptGrace.clear() }
        }
        ::ask
    }
}
