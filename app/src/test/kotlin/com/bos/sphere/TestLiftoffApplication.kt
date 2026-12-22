package com.bos.sphere

import androidx.compose.runtime.snapshots.Snapshot
import java.lang.reflect.Method
import org.robolectric.TestLifecycleApplication

/**
 * The app's own application, for every Robolectric test of this module (src/test/resources/robolectric.properties).
 *
 * Tests that never compose anything still write Compose state: the settings objects hold it. In the app a write is announced by Compose's
 * own listener on the main looper; between tests there is none, or its message went away with the last test's looper. The write then stays
 * pending in the process, and the next class with a Compose rule waits for it before its first line, until "Compose did not get idle after
 * N attempts in 60 SECONDS". Which class that was depended on the order and on who shares a Robolectric sandbox with whom
 * (docs/decisions/testFlake.md). Announcing what earlier tests left, before each test, ends that.
 */
class TestLiftoffApplication : LiftoffApplication(), TestLifecycleApplication {
    override fun beforeTest(method: Method?) = Snapshot.sendApplyNotifications()
    override fun prepareTest(test: Any?) = Unit
    override fun afterTest(method: Method?) = Unit
}
