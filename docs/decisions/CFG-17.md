# Decision: CFG-17, who sees the Lab (spikes) category

**Status: hidden in release builds.** Section 5 of the spec says the Lab category (spikes SPK-01 to SPK-07 and the developer checks) is for debug builds. The alpha release APK listed it too, so the spikes could be run on the APK testers installed. The app is on Play now, so the default is the spec's: a release build does not list the Lab.

## What the build does

- `BuildConfig.LAB_VISIBLE` (app module) is generated for every build type.
- **Debug builds: always true.** Nothing changes that.
- **Release builds: false unless `-Pliftoff.lab=true`.** The signed-release workflow has the same switch ("List the Lab"), off by default, for a build that goes to someone who runs the spikes.
- `LabGate.visible(debug, labVisible)` is `debug || labVisible`. `SettingsCategories.kt` lists the Lab category only when this is true and a spike exists.
- Tests: `LabGateTest` pins both settings of the gate, that a debug build has the field on, the Gradle default and the property name, and that the category is listed through the gate.

## Undo

If the owner wants the Lab back in what testers get from Play: start the workflow with the switch on, or change `== "true"` to `!= "false"` for `labVisibleRelease` in `app/build.gradle.kts`.
