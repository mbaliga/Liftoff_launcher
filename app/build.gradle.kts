plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Build identity shown in Settings → About, taken from git so every APK is traceable to a commit.
fun git(vararg args: String): String = providers.exec {
    commandLine("git", *args)
    workingDir = rootDir
    isIgnoreExitValue = true
}.standardOutput.asText.get().trim()
val gitSha = git("rev-parse", "--short", "HEAD").ifEmpty { "unknown" }
val gitDate = git("show", "-s", "--format=%cs", "HEAD").ifEmpty { "unknown" }

// The Play version code. It used to be the commit count, which goes DOWN when a long branch is squash-merged (636 commits on
// the branch the 10 December bundles came from, 14 on main after a squash), and is 1 in a shallow clone. It is now the
// commit time: minutes since versionCodeEpochSeconds, above a fixed base that clears every code uploaded so far. A squash, merge
// or rebase always makes a commit with a later committer time, so the code rises whatever the merge style, and the same
// commit always builds the same code. tools/check_version_code.sh proves it on every pull request.
val versionCodeBase = 1_000 // highest code ever built for Play before this scheme: 636 (7c55030c, 10 December 2026)
val versionCodeEpochSeconds = 1_796_083_200L // 2026-12-01T00:00:00Z
val gitTimeSeconds = git("show", "-s", "--format=%ct", "HEAD").toLongOrNull()
val liftoffVersionCode: Int = versionCodeBase + (((gitTimeSeconds ?: versionCodeEpochSeconds) - versionCodeEpochSeconds) / 60L).coerceIn(0L, 2_000_000_000L).toInt()

// CFG-20: the Play listing is com.asoc.liftoff. Every release build (APK and bundle) gets that ID by default; a trial APK can
// use another with -Pliftoff.applicationId=<id>, but a bundle with any other ID is refused (checkPlayIdentity below).
// Debug and benchmark builds keep com.bos.sphere, so they install beside the Play app.
val playApplicationId = "com.asoc.liftoff"
val trialApplicationId: String? = (findProperty("liftoff.applicationId") as String?)?.trim()?.takeIf { it.isNotBlank() }

// CFG-17: whether the Lab category (spikes and developer checks) is listed in release builds. Hidden by default now that the
// app is on Play; a build for a tester who runs the spikes passes -Pliftoff.lab=true. Debug builds always list it.
val labVisibleRelease: Boolean = (findProperty("liftoff.lab") as String?)?.trim()?.lowercase() == "true"

// INP-01, INP-05: the app module's own JVM + Robolectric test setup (same offline runtime jars as feature-grid).
val robolectricRuntime14: Configuration by configurations.creating { isTransitive = false }
val robolectricRuntime15: Configuration by configurations.creating { isTransitive = false }
// W89 (compileSdk/targetSdk 36): a test with no @Config(sdk=...) pin now defaults to the manifest's targetSdkVersion
// (36 = Android 16/"Baklava"), so Robolectric needs this shadow jar offline too, same as 14 and 15 below.
val robolectricRuntime16: Configuration by configurations.creating { isTransitive = false }
val robolectricJarDir = layout.buildDirectory.dir("robolectric-jars")
val robolectricJars = tasks.register<Copy>("robolectricJars") {
    from(robolectricRuntime14)
    from(robolectricRuntime15)
    from(robolectricRuntime16)
    into(robolectricJarDir)
}

// Real release signing, set up only inside CI (see .github/workflows/release-build.yml) from the
// LIFTOFF_UPLOAD_KEYSTORE_* repo secrets; a local/offline build has none of these env vars and keeps
// falling back to the debug key below, same as before.
val releaseKeystorePath: String? = System.getenv("LIFTOFF_UPLOAD_KEYSTORE_PATH")

android {
    namespace = "com.bos.sphere"
    compileSdk = 36

    defaultConfig {
        // CFG-20: debug and benchmark builds. Release builds take the Play ID (androidComponents, below). Code never reads
        // the literal (it uses packageName), and the Kotlin namespace stays com.bos.sphere either way.
        applicationId = trialApplicationId ?: "com.bos.sphere"
        minSdk = 31
        targetSdk = 36
        versionCode = liftoffVersionCode
        versionName = "0.2.0"
        buildConfigField("String", "GIT_SHA", "\"$gitSha\"")
        buildConfigField("String", "GIT_DATE", "\"$gitDate\"")
    }

    if (releaseKeystorePath != null) {
        signingConfigs {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("LIFTOFF_UPLOAD_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LIFTOFF_UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("LIFTOFF_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // CFG-17: the Lab (spikes) category is always listed in debug builds.
            buildConfigField("boolean", "LAB_VISIBLE", "true")
        }
        release {
            // CFG-17: hidden unless -Pliftoff.lab=true (docs/decisions/CFG-17.md).
            buildConfigField("boolean", "LAB_VISIBLE", labVisibleRelease.toString())
            // Optimised (R8) build for daily use. Signed with the real upload key when CI supplies one
            // (LIFTOFF_UPLOAD_KEYSTORE_* secrets, see .github/workflows/release-build.yml); otherwise falls
            // back to the debug key so a local/offline build still installs without a keystore (not
            // upload-able to the Play Store as-is).
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (releaseKeystorePath != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        // NFR-01 to NFR-05: the variant the macrobenchmarks (benchmark/, not in the offline build) install: release code,
        // debug key, profileable (src/benchmark/AndroidManifest.xml). Never shipped.
        create("benchmark") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            isDebuggable = false
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            test.dependsOn(robolectricJars)
            test.maxHeapSize = "2g" // wave 22: the tour suites keep a 500-app home, a seeded monkey walk and many Robolectric activities in one JVM; the default 512 MB made Compose "never idle" under GC pressure
            test.systemProperty("robolectric.offline", "true")
            test.systemProperty("robolectric.dependency.dir", robolectricJarDir.get().asFile.absolutePath)
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.applicationId.set(trialApplicationId ?: playApplicationId)
    }
}

// CFG-20: a bundle is only ever built for Play, so it must carry the listing's ID and a real, rising version code.
val checkPlayIdentity = tasks.register("checkPlayIdentity") {
    group = "verification"
    description = "Fails when a release bundle would carry the wrong application ID or a version code Play has already seen."
    val id = trialApplicationId ?: playApplicationId
    val expected = playApplicationId
    val code = liftoffVersionCode
    val base = versionCodeBase
    val hasCommitTime = gitTimeSeconds != null
    doLast {
        println("Play identity: applicationId=$id versionCode=$code")
        if (id != expected) throw GradleException("A release bundle must be built as $expected, not $id (-Pliftoff.applicationId is for trial APKs).")
        if (!hasCommitTime || code <= base) throw GradleException("No usable commit time for the version code (got $code): build from a git checkout.")
    }
}
tasks.matching { it.name == "packageReleaseBundle" || it.name == "bundleRelease" }.configureEach { dependsOn(checkPlayIdentity) }

// Used by tools/check_version_code.sh and the workflows.
tasks.register("printPlayIdentity") {
    group = "help"
    description = "Prints the release application ID and version code of this commit."
    val id = trialApplicationId ?: playApplicationId
    val code = liftoffVersionCode
    doLast { println("applicationId=$id"); println("versionCode=$code") }
}

dependencies {
    implementation(project(":core-design"))
    implementation(project(":core-data"))
    implementation(project(":feature-search"))
    implementation(project(":feature-grid"))
    implementation(project(":shaders"))
    implementation(project(":core-capabilities"))
    implementation(project(":core-launch"))
    implementation(project(":core-input"))
    implementation(project(":core-quality"))
    implementation(project(":core-catalog"))
    implementation(project(":core-signals"))
    implementation(project(":feature-dock"))
    implementation(project(":feature-desktop"))
    implementation(project(":feature-launchpad"))
    implementation(project(":crash-recovery"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    robolectricRuntime14("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    robolectricRuntime15("org.robolectric:android-all-instrumented:15-robolectric-14663667-2-i7")
    robolectricRuntime16("org.robolectric:android-all-instrumented:16-robolectric-13921718-2-i7")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// NFR-08: fail when the release APK is over the download budget (see apk-size.gradle.kts).
apply(from = "apk-size.gradle.kts")
