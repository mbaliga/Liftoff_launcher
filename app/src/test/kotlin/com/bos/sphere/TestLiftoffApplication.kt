package com.bos.sphere

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean
import org.robolectric.TestLifecycleApplication

/**
 * The app's own application, for every Robolectric test of this module (src/test/resources/robolectric.properties).
 *
 * Compose announces writes to its state from a message on the main looper, and a Compose rule waits until every write is announced. Compose
 * sets that up once per process and keeps a "message is on its way" flag. A test that writes state and ends takes the message with it
 * (Robolectric empties the looper), the flag stays up, and Compose never posts another one: every later class with a Compose rule in the same
 * Robolectric sandbox then ends in "Compose did not get idle after N attempts in 60 SECONDS" (docs/decisions/testFlake.md).
 *
 * So each test gets its own announcer, which cannot inherit such a flag, and starts with nothing left over from the one before.
 */
class TestLiftoffApplication : LiftoffApplication(), TestLifecycleApplication {
    private val onItsWay = AtomicBoolean(false)
    private var announcer: ObserverHandle? = null

    override fun beforeTest(method: Method?) {
        Snapshot.sendApplyNotifications()
        val main = Handler(Looper.getMainLooper())
        announcer = Snapshot.registerGlobalWriteObserver {
            if (onItsWay.compareAndSet(false, true)) main.post { onItsWay.set(false); Snapshot.sendApplyNotifications() }
        }
    }

    override fun prepareTest(test: Any?) = Unit

    override fun afterTest(method: Method?) { announcer?.dispose(); announcer = null }
}
