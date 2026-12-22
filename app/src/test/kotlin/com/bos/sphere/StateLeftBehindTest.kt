package com.bos.sphere

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** testFlake: a test that ends right after a state write must not stop later tests from having theirs announced, which keeps a Compose rule waiting for a minute. */
@RunWith(RobolectricTestRunner::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@Config(sdk = [34])
class StateLeftBehindTest {
    @Test fun a_aTestEndsRightAfterAWrite() {
        // Compose's own announcer starts with the first composition of the process.
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent { }
        shadowOf(Looper.getMainLooper()).idle()
        Snapshot.notifyObjectsInitialized()
        LEFT.intValue++
        assertTrue("written and not announced", Snapshot.current.hasPendingChanges())
    }

    @Test fun b_theNextTestStartsCleanAndItsWritesAreAnnounced() {
        assertFalse("nothing left over", Snapshot.current.hasPendingChanges())
        Snapshot.notifyObjectsInitialized()
        LEFT.intValue++
        assertTrue(Snapshot.current.hasPendingChanges())
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("announced once the main looper has run", Snapshot.current.hasPendingChanges())
    }

    private companion object { val LEFT = mutableIntStateOf(0) }
}
