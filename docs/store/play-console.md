# Liftoff: Play Console answer sheet

What to type into the Play Console, checked against the code of the release candidate (December 2026). The app is already in testing
there; use this to compare the answers given so far. Texts and the icon are in `fastlane/metadata/android/en-US/`.

| | |
|---|---|
| Application ID | `com.asoc.liftoff` (every release build; a bundle with another one cannot be built) |
| Name | Liftoff |
| Category | Personalization |
| Tags | launcher, home screen, customisation |
| Website | https://asystemofcells.com/liftoff |
| Privacy policy | https://asystemofcells.com/liftoff/privacy |
| Target API | 36 (Android 16), minimum 31 (Android 12) |
| Price | free, no in-app purchases, no ads |

## App content: data safety

**Does the app collect or share any of the required user data types? Yes, one.** Play counts data as collected when it leaves the phone.

| Data type | Collected | Shared | Why, and is it optional |
|---|---|---|---|
| App activity: **In-app search history** (what is typed in Radar) | Yes | No, see note 1 | App functionality. Processed ephemerally by us (we never receive it). Optional: Web suggestions can be turned off |
| Everything else | No | No | |

Encrypted in transit: yes (HTTPS only). Deletion request: we hold nothing; uninstalling removes everything the app stored.

Note 1. The text goes straight from the phone to the search engine the person picked (DuckDuckGo by default) and to Google Play's
suggestion service. Play does not count a transfer as sharing when the person starts it and expects it. Suggestions load while typing, before
Enter, so if a reviewer disagrees, answer "Shared: yes, App functionality" for the same row; both answers are honest.

Not collected, because it never leaves the phone:

- **Notifications** (title, text, sender). Shown in Comms, and kept as a history of up to 5,000 entries in the app's private storage until the
  person deletes it (Settings, Side panel, Clean up), or not kept at all with Keep notification history off. Excluded from cloud backup and device transfer.
- **Contacts** (the list itself; a name typed in Radar is search text, and is held back only when Radar may read contacts and finds it there), **app usage**, **installed apps**, **file names** of folders the person picked.
- **Voice**. Radar uses only the phone's on-device recogniser (`createOnDeviceSpeechRecognizer`, Android 13 and later); where there is none, the
  microphone button does not exist. No audio is sent anywhere or kept. (The earlier version of this sheet said the opposite; that code is gone.)

## App content: permission declarations

**QUERY_ALL_PACKAGES** (form). Core purpose: *Launcher app*.

> Liftoff is a home screen replacement. It declares the HOME and DEFAULT intent filters and requests the system Home role. Its core function is to
> show, search and open every app on the device, in the drawer, on the home pages, in search and in the notification list. It cannot do that without
> seeing all installed apps. The list is used on the device only and is never transmitted.

**Notification access** (`NotificationListenerService`). There is no form, but reviewers look for the explanation before the system page. It is in the app:
a full screen that says what is read, that it stays on the phone and that a history is kept, with "Allow notification access" and "Not now". It is
shown when the person first opens Comms or the media line's prompt, never at start-up.

**Foreground service, type special use** (`FOREGROUND_SERVICE_SPECIAL_USE`, form, asks for a short video).

> Optional motion gestures (shake, flick, flip, face down) that run a shortcut the person chose while another app is open. Off by default;
> turned on in Settings, Home, Gestures and motion, "in the background". It must react at the moment of the gesture, so it cannot be deferred or batched, and no
> other foreground service type describes listening to the motion sensors for a launcher's gestures. A notification shows while it runs and it stops
> with the switch; it does not listen while the screen is off.

The video: turn the switch on, show the notification, open another app, shake, the shortcut runs, turn the switch off.

**Usage access** (`PACKAGE_USAGE_STATS`): optional, for recently used apps opened outside Liftoff. Explained in the app before the system page.
**Contacts, microphone**: optional, asked on first use after an explanation.
**Do Not Disturb access**: only for the sound shortcuts.
**Internet**: Radar's web and Play Store suggestions, nothing else.

Not requested: location, phone, SMS, camera, accessibility service, all-files access, drawing over other apps, exact alarms.

## App content: the rest

- Ads: none. App access: everything works without a login. Target audience: 18 and over is the simplest true answer (not made for children).
- Content rating: Utility, Productivity, Communication, or Other. Everyone.
- News, health, finance, government: no.

## Listing graphics

The icon is ready. The feature graphic (1024 x 500) and 2 to 8 screenshots have to come from a phone: see
`fastlane/metadata/android/en-US/images/README.md`.

## Each upload

1. Actions, "Build signed release", Run workflow, on the branch or `main`. Leave the Lab switch off.
2. The run prints the application ID, version code and signing certificate of the bundle and fails if one is wrong. The version code comes from the time of
   the commit, so a later commit always has a higher one.
3. Download `liftoff-release-aab` and upload it to the testing track. Release notes: `fastlane/metadata/android/en-US/changelogs/default.txt`.
