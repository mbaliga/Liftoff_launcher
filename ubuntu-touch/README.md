# Liftoff for Ubuntu Touch

A native app for Ubuntu Touch, written in QML for the phone's own Qt (5.12 on 20.04, 5.15 on 24.04). It is not the Android
launcher in a container and not a web page in a window.

## What it can and can't be

**It can't replace the home screen.** Lomiri draws the home screen, the app drawer, the left-edge launcher and the lock screen
itself, and has no setting or interface that hands one of them to an app. So there is no "set as default" here, no Home gesture
that comes back to Liftoff, and nothing is offered in the app that pretends otherwise. People have swapped Lomiri's drawer by
editing the read-only system image; that has to be redone after every system update and Liftoff does not do it.

**It opens beside the home screen**, like any app. The first run suggests pinning it to the left-edge launcher, so it is one swipe
and one tap away.

| Liftoff on Android | Here |
|---|---|
| Cards on an arc, and the globe | Yes. The same formulas, checked against `docs/spherelauncher13.html` (`fixtures/sphere-vectors.json`) |
| The real list of installed apps, opening them | Yes, from the `.desktop` files Lomiri reads. New and removed apps show when you come back to Liftoff |
| Radar | App names, words inside them, initials and keywords, the most used first; a web search opens in the browser if you leave it on |
| Favourites, their order, recently opened, hidden apps | Yes. "Recent" means opened from Liftoff: Lomiri doesn't tell apps what else was opened |
| Ground Control, kept between starts | Home shape, curve, icon size, label, globe drift, clock, theme, accent, web search, hidden apps |
| Themes | Night, Black, Paper, and four accents |
| Comms (notifications) | No. An app can't read other apps' notifications |
| Home screen pages, folders, widgets, dock | No, they belong to a home screen. Favourites take the place of pages |
| Gestures over other apps, wake by motion, lock screen | No, not open to apps |

## Why the package is unconfined

A confined app may not read other apps' `.desktop` files or list the folders they are in, and that list is the whole point
(Launchpad bug 1437393, closed as won't fix). So `liftoff.apparmor` asks for the `unconfined` template. The OpenStore accepts
such apps only after a person has looked at them. What Liftoff does with it: reads `.desktop` files and icons from the folders in
`qml/AppInventory.js`, writes its own settings, and asks the system to open an address. It makes no network connections;
`tools/check_ut_packaging.py` fails if a file uses Qt's network parts.

If a phone refuses the reading anyway, Liftoff says so and offers to try again. It never shows made-up apps.

## Proven, and not

Proven in CI: the list, search, settings and geometry (Node); the app itself, first run to settings after a restart, in a window
with OpenGL and without a graphics driver, on x86 and ARM, with Qt 5.15 (`tests/tst_liftoff.qml`); the package builds and
click-review has one note, the manual look at `unconfined`.

Not proven: anything on a phone. In particular that opening system apps through `application:///name.desktop` works from an app,
how it scrolls, and Qt 5.12, which no CI machine has. `docs/DEVICE_CHECKLIST_UT.md` lists what to try.

## Layout

- `app/qml/Main.qml` holds the state; `State.js`, `AppInventory.js`, `Themes.js` and `SphereMath.js` hold the logic and run in Node.
- `node --test ubuntu-touch/app/tests/*.test.js`
- `QML_XHR_ALLOW_FILE_READ=1 qmltestrunner -input ubuntu-touch/app/tests/tst_liftoff.qml` (Qt 5 won't read local files from QML
  without that variable; the `.desktop` file sets it too)
- `node tools/gen_sphere_vectors.js --check`, `python3 tools/check_ut_packaging.py`
- `cd ubuntu-touch/app && clickable build` makes one click for every processor. The framework is `ubuntu-sdk-20.04-qml`: 24.04
  phones keep that one for QML-only apps, 32-bit phones included.

## Before the OpenStore

The click is named `liftoff.mbaliga` and its maintainer address is a stand-in. The name can't change after the first upload. Both
are in `app/manifest.json.in`; the name is also in `app/qml/Main.qml` and `app/qml/AppInventory.js`, and the packaging check
fails if they differ.
