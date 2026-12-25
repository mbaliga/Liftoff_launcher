# Liftoff

> **Constellation** · `state: active` · public · [registry: `Personal-Tracker/CONSTELLATION.md`](https://github.com/mbaliga/Personal-Tracker/blob/main/CONSTELLATION.md)
> An Android home screen (Kotlin and Jetpack Compose, not an AOSP fork). On Google Play in testing as `com.asoc.liftoff`.

Liftoff opens on **Glance**: a large clock, the music that is playing and four corners, over a quiet wallpaper. Pages of apps and widgets are
off until you want them. **Radar** is the one search, **Comms** the one place for notifications. What it does today is in
[FEATURES.md](FEATURES.md), its state in [STATE.md](STATE.md), the checks to do on a phone in [DEVICE_CHECKS.md](DEVICE_CHECKS.md). The
specification is `docs/Spec.md`; how far each requirement is, `docs/SPEC_STATUS.md`; why things are as they are, `docs/decisions/README.md`.

The app was called Sphere until November 2026. The Kotlin packages (`com.bos.sphere`) and some class names (Launchpad for Comms,
`SphereTheme`) still carry the old names on purpose.

## Module layout

| Module | Responsibility |
|---|---|
| `:app` | Single-Activity Compose host, manifest (HOME + DEFAULT), set-as-default flow, `HomeScreen`, Ground Control settings, the recovery wiring |
| `:core-design` | Hyle/Aarso design system: color, type, shapes, themes, motion, the in-app translation tables (`L10n`, 8 languages) |
| `:core-data` | Preference stores, the state export/import codec, `AppRepository` over `LauncherApps`, crash-loop guard (`CrashLoopGuard`), one-time retired-key cleanup (`RetiredPrefKeys`) |
| `:core-catalog` | Home item catalog, drawer, widgets, badges, profiles, package reconcile |
| `:core-capabilities` | Capability report and OEM notes (CFG-08, NFR-21) |
| `:core-launch` | Launching apps, shortcuts and intents |
| `:core-input` | Shortcut registry, key routing, context menus, the puck, gestures |
| `:core-quality` | Budgets, contrast and accessibility helpers, and the NFR audit tests |
| `:core-signals` | The signal level that drives the background and the media/now-playing state |
| `:feature-sphere` | The first prototype's coverflow and all-apps globe. Kept and tested, but **not part of the app**: nothing depends on it |
| `:feature-grid` | The Pages home, Glance and the other landings, the two-slot `SignalBackground`, corners and palettes, Radar's screen (Flat, Filmstrip, Orbit), the XMB-style settings space |
| `:feature-search` | Radar's providers and wiring (apps, settings, files, shortcuts, calculator) over the shared engine, plus the always-on keyboard |
| `:feature-dock` | The dock, workspaces and the Desktop-class footprint |
| `:feature-desktop` | The desktop surface and its widgets |
| `:feature-launchpad` | Comms (the left card), the Recents panel (right card) and notification groups |
| `:search-engine` | Vendored `search-core` from Shared-Libraries-asoc: query language, facets, relative dates, natural-language interpretation, ranking; and the Radar provider model |
| `:crash-recovery` | Vendored `crash-recovery` 1.4.0 from Shared-Libraries-asoc: the crash splash and recovery screen (readable report, Copy, Save, Share, Continue, loop-gated Reset), plain android.widget; our Safe mode is its second layer |
| `:shaders` | AGSL capability gate (`RuntimeShader` is API 33+) with a fallback path |

Removed in wave 15 and later: the background gallery and its picture and wallpaper options, Radar's typed prefixes and `!bang`
syntax, the bottom search field, and the full-screen portrait Comms.

## What works now

See [FEATURES.md](FEATURES.md). One part lives outside the app:

- **Liftoff Studio (`web/liftoff-studio/`, wave 56):** a static browser page that edits a Liftoff configuration off the device with a live drawing of the home (Glance, pages, Radar, the drawer disc, Comms, Recents) beside the six settings tabs, keeps named profiles in the browser, and reads and writes the files the app's Backup uses. No build step, no external request; not yet published (see `web/liftoff-studio/README.md`).
  While it has no address, nothing in the app points to it (`LiftoffStudio.PUBLISHED`).

## Building

Requires the Android SDK (platform 36). Point Gradle at it via
`local.properties`:

```
sdk.dir=/path/to/android-sdk
```

Then:

```
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest   # JVM tests incl. Robolectric screenshot smoke tests
```

`ScreenshotTest` (in `:feature-grid`) renders the main surfaces to `feature-grid/build/screenshots/`.

Every pull request runs `.github/workflows/ci.yml`: lint, all unit tests, a debug build and an optimised release build with the
Play ID and version code checked. The signed build for Play is "Build signed release" (`release-build.yml`), started by hand; it
is the only one that uses the upload key. Release builds are `com.asoc.liftoff`, debug builds `com.bos.sphere`, and the version code comes
from the time of the commit ([docs/decisions/CFG-20.md](docs/decisions/CFG-20.md)). What to type into the Play Console:
[docs/store/play-console.md](docs/store/play-console.md).

Notes:
- `minSdk 31`, `targetSdk 36`. AGSL effects are gated to API 33+ (`ShaderCapability`) with a
  flat fallback for reach.
- The prototype `spherelauncher13.html` remains the visual source of truth for look/feel.

## Do not touch

- The **AGSL shader path is capability-gated to API 33+** — don't ungate it (flat fallback below 33).
- **Play-Integrity posture: no root / no Shizuku dependency** — keep it.
- `core-design` reimplements a Hyle-like palette — a tracked Hyle-consumer debt (see registry); do not "fix" it ad hoc.

## Licence

Licensed under the [Apache License 2.0](LICENSE) (SPDX: `Apache-2.0`). Copyright 2026 Madhav Baliga.
