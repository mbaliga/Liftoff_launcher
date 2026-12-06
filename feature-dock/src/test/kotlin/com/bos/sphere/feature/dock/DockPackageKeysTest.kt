package com.bos.sphere.feature.dock

import android.content.ComponentName
import android.os.Parcel
import android.os.Process
import android.os.UserHandle
import com.bos.sphere.core.data.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * DCK-02/DCK-03: a bare usage-event package name has to resolve back to one [AppEntry.key], and the dock must not pick
 * an arbitrary profile when the same package is installed both personally and at work.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DockPackageKeysTest {
    private fun handle(id: Int): UserHandle {
        val p = Parcel.obtain(); p.writeInt(id); p.setDataPosition(0)
        return UserHandle.CREATOR.createFromParcel(p).also { p.recycle() }
    }
    private val workUser = handle(10)
    private fun app(pkg: String, user: UserHandle) = AppEntry(pkg, ComponentName(pkg, "M"), pkg, user) { null }

    @Test fun DCK_02_aPackageInstalledInBothProfilesResolvesToThePersonalCopyByDefault() {
        // The work copy is first in the list, as it would be whenever it happens to be installed/queried first;
        // the arbitrary `.first()` resolution used to pick it regardless, even though nothing used it.
        val apps = listOf(app("com.example.app", workUser), app("com.example.app", Process.myUserHandle()))
        val keyByPackage = DockPackageKeys.resolve(apps, sessionUsed = emptySet())
        assertEquals(apps[1].key, keyByPackage["com.example.app"])
    }

    @Test fun DCK_02_aPackageThisSessionActuallyLaunchedWinsOverTheProfileFallback() {
        // The personal copy is listed first here, but this session opened the work copy, so the usage sighting
        // for that package should resolve to the work copy Liftoff itself launched, not just "whichever is personal".
        val apps = listOf(app("com.example.app", Process.myUserHandle()), app("com.example.app", workUser))
        val keyByPackage = DockPackageKeys.resolve(apps, sessionUsed = setOf(apps[1].key))
        assertEquals(apps[1].key, keyByPackage["com.example.app"])
    }

    @Test fun DCK_02_aPackageInstalledOnceResolvesNormally() {
        val apps = listOf(app("com.example.solo", Process.myUserHandle()))
        val keyByPackage = DockPackageKeys.resolve(apps, sessionUsed = emptySet())
        assertEquals(apps[0].key, keyByPackage["com.example.solo"])
    }
}
