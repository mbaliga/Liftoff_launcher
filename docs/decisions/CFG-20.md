# Decision: CFG-20, package identity (application ID)

**Status: decided.** The owner created the Play listing as `com.asoc.liftoff` and the signed bundles of 10 December 2026 carry it, so that is Liftoff's application ID for good (option B below). The Kotlin namespace stays `com.bos.sphere`.

How the build keeps to it (`app/build.gradle.kts`):

- **Release builds are `com.asoc.liftoff`** without any flag. Debug and benchmark builds stay `com.bos.sphere`, so a developer build updates the developer build already on a phone instead of touching the Play one.
- **A bundle with another ID cannot be built.** `checkPlayIdentity` runs before the bundle is packaged and fails for any other ID; `-Pliftoff.applicationId=<id>` still works for a trial APK. The signed-release workflow then reads the ID back out of the finished bundle (`tools/aab_info.py`).
- **The version code only rises.** It was the commit count, which falls when a long branch is squash-merged (636 commits on the branch the last bundles came from, 14 on main), and Play refuses a lower code. It is now 1000 plus the minutes between 1 December 2026 and the commit's time. `tools/check_version_code.sh` proves on every pull request that a squash, a merge and a rebase all give a code at least as high as the branch's.

One consequence for a phone that still has an old `com.bos.sphere` build signed with another key: both declare the permission `com.bos.sphere.permission.READ_SEARCH`, and Android refuses the second app when the two signatures differ. Uninstall the old build first.

The rest of this record is the audit and the options as they stood before the decision.

## Why it matters

Changing the application ID later makes Android treat the new build as a different app. Existing installs do not update; they sit beside it, with their own data, and the user would have to set the new one as home again and re-import a setup file. The ID also becomes the Play listing's permanent identity.

## What is already safe (audited in this stream)

- **Code never reads the literal.** Every `ComponentName` is built from `app.packageName` (the desktop activities in `DesktopController`, the dock's run activity, the notification listener). The only literals are class names under the Kotlin namespace `com.bos.sphere`, which is independent of the application ID (`namespace` in `app/build.gradle.kts`).
- **Intent actions and extras** in the automation contract (`com.bos.sphere.action.*`, `com.bos.sphere.extra.*`) are plain strings, not tied to the ID. Changing the ID does not break them, but it is the right moment to decide whether they should be renamed too (a breaking change for anyone who has automation built on them).
- **Manifest.** No `android:authorities`, no custom permission names and no `<queries>` entries depend on the ID. `taskAffinity="com.bos.sphere.desktop"` is only a task name.
- **Backup and state.** The state file does not contain the ID. Device-bound values (widget ids, the private background path, which holds `/data/user/0/<id>/files/...`) are never imported (tested), so a setup exported from one ID imports into another.
- **Benchmarks.** `benchmark/src/main/kotlin` targets `com.bos.sphere` by literal in three files and must follow whichever ID is chosen.

## Scaffolding added (non-breaking)

- `app/build.gradle.kts` reads `-Pliftoff.applicationId=<id>`; with no property the ID was exactly `com.bos.sphere` (now: `com.asoc.liftoff` for release builds). This lets a trial build with the candidate ID be installed beside the current one to check that nothing depends on the literal. Test: `CFG_20_releaseBuildsCarryThePlayIdAndABundleCannotCarryAnother`.
- Guard tests (`CFG_20_*` in `core-data`) fail if a literal `ComponentName("com.bos...")` or a literal package is introduced in main code, so the audit above stays true.

## Product flavours (`core` / `elevated`): not added, on purpose

Section 5 names two flavours. Adding `productFlavors` now would change task names (`assembleRelease` would build every flavour), move the APK to `outputs/apk/<flavour>/release` (which breaks `checkReleaseApkSize`, NFR-08, and the benchmark module's expectations), and change the release signing path. Whether the elevated flavour exists at all for the first public release is itself an open decision in section 16. So flavours are left as an option below, not scaffolded.

## Options

| Option | Result | Cost |
| --- | --- | --- |
| A. Keep `com.bos.sphere` | No migration, existing installs keep updating | The ID says "bos", not Liftoff; permanent once published |
| B. Change to a Liftoff ID (for example `app.liftoff.launcher`) **before** the first public build | Clean identity | Existing alpha installs become a separate app: install the new one, set it as home, import a setup file (CFG-01/02 make this a minutes-long step). Benchmarks and any external automation need the new ID |
| C. Change later | Not recommended | Same as B but with real users stranded |
| D. Keep the ID for `core` and use `<id>.elevated` for an elevated flavour | Both can be installed side by side | Needs the flavour work above; only relevant if the elevated flavour ships |

## Recommendation

Decide before the closed beta. If the name Liftoff is staying, take B now: the only users affected are alpha testers, the state export already carries everything that is theirs, and the cost only grows. If the name is not settled (section 16 also lists a trademark check), take A and revisit before any store listing, accepting a one-time migration for alpha testers then.

## Closed

Option B, with the ID `com.asoc.liftoff`. The benchmark files still target `com.bos.sphere`, which is right: the benchmark build type keeps that ID. The automation action strings (`com.bos.sphere.action.*`) are unchanged on purpose, so automations keep working.
