# releaseSigning (wave 88): the release APK/AAB can't be uploaded to the Play Store

Source: owner uploaded a session-built `app-release.apk`/`.aab` to the Play Console and got back "You uploaded an
APK or Android App Bundle that was signed in debug mode. You need to sign your APK or Android App Bundle in
release mode."

## What was wrong

`release { signingConfig = signingConfigs.getByName("debug") }` was deliberate (see the old comment it replaced:
"signed with the debug key so it installs without a keystore") - it lets anyone build and sideload a release build
without owning a keystore, which is right for day-to-day use, but the Play Store requires the upload to be signed
with a real release (or Play App Signing upload) key, which the debug key is not and can never be.

The owner already has a real upload keystore, stored as four GitHub Actions repo secrets:
`LIFTOFF_UPLOAD_KEYSTORE_B64` (the `.jks` file, base64-encoded), `LIFTOFF_UPLOAD_KEYSTORE_PASSWORD`,
`LIFTOFF_UPLOAD_KEY_ALIAS`, `LIFTOFF_UPLOAD_KEY_PASSWORD` - but nothing in the repo read them; no workflow existed
that built a release at all. A session like this one has no access to GitHub Actions secrets (they're injected
only inside an Actions runner), so it can never produce a Play-Store-signable build itself, regardless of what
signing config `app/build.gradle.kts` has.

## Decision

Two parts:

1. **`app/build.gradle.kts`**: the release `signingConfig` now picks the real signing config when a
   `LIFTOFF_UPLOAD_KEYSTORE_PATH` env var is present (meaning something - here, CI - already decoded the keystore
   to a local file), reading the matching password/alias/password from `LIFTOFF_UPLOAD_KEYSTORE_PASSWORD`/
   `LIFTOFF_UPLOAD_KEY_ALIAS`/`LIFTOFF_UPLOAD_KEY_PASSWORD`. With no such env var - every local/offline/session
   build, including this one - it falls back to the debug key exactly as before, so nothing changes for day-to-day
   sideloading.

   ```kotlin
   val releaseKeystorePath: String? = System.getenv("LIFTOFF_UPLOAD_KEYSTORE_PATH")
   // ...
   signingConfig = if (releaseKeystorePath != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
   ```

2. **`.github/workflows/release-build.yml`** (new): a manual-dispatch-only workflow (never runs on push, same
   pattern as `liftoff-studio-pages.yml`) that decodes `LIFTOFF_UPLOAD_KEYSTORE_B64` to a temp file, sets the four
   env vars above, runs `:app:assembleRelease :app:bundleRelease`, deletes the decoded keystore file, and uploads
   the resulting `app-release.apk`/`app-release.aab` as workflow artifacts. Accepts an optional
   `applicationId` dispatch input, forwarded as `-Pliftoff.applicationId=<id>` (CFG-20), for a trial build under
   a different package name without editing the file.

No new keystore was generated and no secret value was read or printed anywhere in this session - the workflow only
references the existing secrets by name, resolved by GitHub Actions itself at run time.

## Verification

- `:app:assembleRelease --offline` with none of the `LIFTOFF_UPLOAD_KEYSTORE_*` env vars set (this session's own
  environment, which cannot hold them) -> **BUILD SUCCESSFUL**, confirming the fallback-to-debug-key path is
  unchanged for a local build.
- The signed-release path (the `LIFTOFF_UPLOAD_KEYSTORE_PATH` branch, and the workflow's secret decoding/env wiring)
  could not be exercised from this session, since it depends on GitHub Actions' own secrets injection - verified by
  reading the Gradle Kotlin DSL and the workflow YAML for correctness, not by a live signed run.

## Not done

- The actual signed-and-uploadable APK/AAB has not yet been produced or confirmed to satisfy the Play Console's
  signing check - that only happens once the owner runs "Build signed release" from the Actions tab and downloads
  the resulting artifacts.
- No automatic trigger (e.g. on a version tag) was added; the workflow only runs when started by hand, matching
  how the only other existing workflow in this repo behaves.

## Later

The bundles of 10 December 2026 were built by this workflow and uploaded. Since then the workflow no longer asks for an application ID (a release build is always `com.asoc.liftoff`, see [CFG-20.md](CFG-20.md)) and it reads the ID, the version code and the signing certificate back out of the finished bundle, failing the run before anything is kept if one of them is wrong.
