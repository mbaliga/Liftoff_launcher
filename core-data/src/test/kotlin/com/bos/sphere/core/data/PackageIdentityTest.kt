package com.bos.sphere.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** CFG-20: the Play listing is com.asoc.liftoff; these tests pin which build carries which ID and that no code depends on the literal. */
class PackageIdentityTest {
    private fun root(): File {
        var d: File? = File("").absoluteFile
        while (d != null && !File(d, "app/src/main").isDirectory) d = d.parentFile
        return d!!
    }

    @Test fun CFG_20_releaseBuildsCarryThePlayIdAndABundleCannotCarryAnother() {
        val gradle = File(root(), "app/build.gradle.kts").readText()
        assertTrue(gradle.contains("""val playApplicationId = "com.asoc.liftoff""""))
        assertTrue("debug and benchmark builds keep the old ID", gradle.contains("""applicationId = trialApplicationId ?: "com.bos.sphere""""))
        assertTrue("release builds take the Play ID", Regex("""withBuildType\("release"\)\) \{ variant ->\s+variant\.applicationId\.set\(trialApplicationId \?: playApplicationId\)""").containsMatchIn(gradle))
        assertTrue("a trial ID is still possible for an APK", gradle.contains("liftoff.applicationId"))
        assertTrue("a bundle is checked before it is packaged", gradle.contains("""it.name == "packageReleaseBundle"""") && gradle.contains("dependsOn(checkPlayIdentity)"))
        assertEquals("the Kotlin namespace stays put whatever the ID", 1, Regex("""namespace = "com\.bos\.sphere"""").findAll(gradle).count())
    }

    @Test fun CFG_20_mainCodeNeverBuildsAComponentFromTheLiteralPackage() {
        val offenders = ArrayList<String>()
        root().walkTopDown()
            .onEnter { it.name != "build" && it.name != ".git" && it.name != "test" && it.name != "benchmark" }
            .filter { it.isFile && it.extension == "kt" }
            .forEach { f ->
                f.readLines().forEachIndexed { i, l ->
                    if (Regex("""ComponentName\(\s*"com\.bos\.sphere"""").containsMatchIn(l) || Regex("""setClassName\(\s*"com\.bos\.sphere"""").containsMatchIn(l)) offenders += "${f.name}:${i + 1}"
                }
            }
        assertTrue("literal package in a component: $offenders", offenders.isEmpty())
    }

    @Test fun CFG_20_manifestHasNoAuthorityOrCustomPermissionThatDependsOnTheId() {
        val manifests = root().walkTopDown().onEnter { it.name != "build" && it.name != ".git" }.filter { it.name == "AndroidManifest.xml" }.toList()
        assertTrue(manifests.isNotEmpty())
        for (m in manifests) {
            val t = m.readText()
            assertFalse("${m.path} declares an authority", t.contains("android:authorities"))
            // PAL-17: the one documented, app-ID-independent permission third-party providers guard with (a public contract; see docs/decisions/CFG-20.md).
            val declared = Regex("""<permission\b[^>]*android:name="([^"]+)"""").findAll(t).map { it.groupValues[1] }.toSet()
            assertTrue("${m.path} declares a permission: $declared", declared.all { it == "com.bos.sphere.permission.READ_SEARCH" })
        }
    }

    /** The code has to rise from one Play upload to the next; the commit count does not when a branch is squash-merged. */
    @Test fun CFG_20_theVersionCodeComesFromTheCommitTimeAndNotTheCommitCount() {
        val gradle = File(root(), "app/build.gradle.kts").readText()
        assertFalse(gradle.contains("rev-list"))
        assertTrue(gradle.contains("--format=%ct"))
        assertTrue(gradle.contains("versionCode = liftoffVersionCode"))
        val base = Regex("""versionCodeBase = ([\d_]+)""").find(gradle)!!.groupValues[1].replace("_", "").toInt()
        assertTrue("above every code uploaded before the change", base > 636)
    }

    @Test fun CFG_20_theDecisionRecordNamesThePlayId() {
        val d = File(root(), "docs/decisions/CFG-20.md").readText()
        assertTrue(d.contains("Status: decided"))
        assertTrue(d.contains("com.asoc.liftoff"))
        assertTrue(d.contains("com.bos.sphere"))
    }
}
