# State: Liftoff

Updated 22 December 2026.

- **Android**: in testing on Google Play as `com.asoc.liftoff` (the owner shared the testing link on 11 December 2026). The last uploaded bundle was built on 10 December from the working branch.
- **Release candidate**: the branch `claude/liftoff-release-candidate` brings the working branch (#12), the badge and Android 16 fix (#13), the store texts, the checks on every pull request and a version code that only rises.
- **Ubuntu Touch**: a separate app picker, not a home screen replacement; on its own branch and pull request.
- **Studio** (`web/liftoff-studio/`): works from a local file, not published. The app shows no link to it until it is.

## What is proven and by what
Unit and Robolectric tests, lint, and an optimised release build, on every pull request. Nothing in this repository can prove how it feels, or what a particular phone maker does to a home app: that is [DEVICE_CHECKS.md](DEVICE_CHECKS.md), and the long lists it was drawn from, `docs/device-checklist.md` and `docs/device-checklist-launchpad.md`.

## Known and open
- `docs/SPEC_STATUS.md` lists every requirement with its status. The rows marked partial mostly wait for a measurement on a device.
- `:core-design` holds a Hyle-like palette of its own: tracked in the registry, not to be fixed here ad hoc.
- `:feature-sphere` (the first prototype's coverflow and globe) is not part of the app.

Older handoffs and the first architecture notes: `HANDOFF.md` and `ARCHITECTURE.md` (June 2026, history).
