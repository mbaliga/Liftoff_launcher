# Liftoff's own widgets, and how it hosts other apps'

## Its own (any launcher can place them)

| Widget | Shows | Press | Hidden |
|---|---|---|---|
| Gate clock | time, date, next alarm | opens Liftoff | |
| Battery | level, state, when it is full, temperature, time of the reading | reads it again | |
| Now playing | the app, playing or paused; previous, play, next | opens that app; the buttons control it | track and artist, until turned on in the widget's options |
| Needs you | how many notifications wait, per app | a row opens the app, the rest opens Comms | what they say, always; app names too, if chosen in the options |
| App pads | up to six apps you pick | opens the app | |
| Digest | how many are in the digest, or held and until when, per app | opens Comms | titles, until Show is pressed on that widget |

The first five are `:feature-homewidgets`. The digest is `DigestWidget.kt` in `:feature-launchpad`.

- **Data.** Battery: Android's battery broadcast. Now playing: media sessions. Needs you and Digest: Liftoff's notification listener,
  package and flags only for Needs you. Pads: `LauncherApps`. Nothing is copied to a file. Options are in the preference file
  `home_widgets`, which stays out of backups because widget ids belong to one phone.
- **Hidden apps.** An app hidden in Liftoff is never named on a widget. It only counts in a total.
- **Sizes.** Each widget hands the launcher several layouts, each with the smallest size it fits (`WidgetKind`, `DigestSize`). The sizes grow
  with the text size, so large text gets a simpler layout and not a cut one.
- **Refresh.** No timer and no alarm. Liftoff redraws when the data changes, while its process runs. Values that can grow old print their
  time ("at 8:15"). The digest looks at the clock only while something is due.
- **Taps.** Explicit, immutable intents to Liftoff's own parts, which check the target before they open it. "Tap to allow" opens Comms, which explains the
  access before it asks. Nothing deletes or sends.
- **States.** Access off, starting, nothing playing, nothing waiting, no apps picked, no reading: each has its own words. Made-up content is only
  in the picker previews.
- **Languages.** The five widgets' texts are in English only. The digest uses Liftoff's own eight languages.

Tests: `feature-homewidgets/src/test`, `DigestWidgetTest`. Pictures: the widget bench in Shared-Libraries-asoc (`widget-shots`, folder `liftoff`).

## Other apps' widgets on Liftoff

| What | How |
|---|---|
| The list | every home screen provider of every profile, except those their app hides from pickers, with name, size and description |
| The preview | the one the app generated (Android 15), else its preview layout, else its picture, else its icon |
| Adding | bind, or Android's own question; then the app's settings screen if it needs one; cancelling gives the id back |
| Size | the cells the app asks for; every new size is sent to it, so it can swap layouts |
| Resizing | handles only for the directions, smallest and largest size the app allows |
| Restart | ids are kept by Android. A lost one is bound again at the next start |
| App removed | the place shows "Not available. Tap to restore." at once, and comes back when the app does (Android may ask) |

Known gaps:
- After moving to a new phone, widgets have to be added again (`PlatformRestoreGuard` drops the ids on purpose). `ACTION_APPWIDGET_HOST_RESTORED` is not handled.
- A work app's widget whose id is lost is not bound again by itself.
- A widget that is bound again keeps its place but not the settings it had in its app.
- The list is read when the picker opens. An app installed meanwhile shows the next time.

## Not checked on a real phone

Battery managers that stop the listener, other launchers' options screens, TalkBack, a work profile, and right-to-left text.
