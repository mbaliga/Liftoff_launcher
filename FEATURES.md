# Liftoff: what it does

What is in the app today, checked against the code in December 2026. What has been confirmed on a phone is a different question: [DEVICE_CHECKS.md](DEVICE_CHECKS.md).

## Home
- **Glance** is the first screen and, on a new install, the whole home: a clock (several digital, analogue and word styles, moved and sized in place by a long press), the date, a line for the music that is playing with its controls, and up to four corner hotspots.
- **Pages** are off until turned on (Settings, Home, Pages): *Paginated* pages, each a grid, a circle or a coverflow strip with its own density, or one *Continuous* scroll. Pages hold apps, folders, shortcuts, widgets and app groups. Nothing is placed for you.
- **Styles** for the pages: Grid, List, a cross media bar (PSP) and a glossy tile scroll (DSi).
- **Edit**: long press, then drag, resize, group into folders, undo and redo. Cancel puts everything back.
- **Corners** hold an app, an action, a palette of several (press and slide), a small readout or a widget that peeks out, separately for portrait and landscape if wanted.
- **Edge style**: the music controls and the notification rail meet the screen edge as a Notch or as a flat Peek panel.
- **Wallpapers**: solid, gradient, picture (still, animated or video), the system's own, or one that follows signal or battery. Calm styles show signal or battery at the edges without covering the wallpaper.

## Drawer
A disc you turn like a dial: letters, categories or recent apps around a Back hub, with a ring of six to eight shortcuts. Private space and the work profile have their own scope; the work profile can be paused there.

## Radar (search)
- Apps, contacts, settings, launcher actions, files in the folders you chose, and the web. Layouts: Orbit, Filmstrip, Flat.
- Plain words, or facets: `type:games`, `used:yesterday`, `launches:>5`, `is:work|recent|frequent|never`, `pkg:`, quotes, `OR`, `-not`.
- Contacts offer call, message and email, and WhatsApp, Telegram or Signal when installed.
- Hold the microphone to speak, on phones with an on-device recogniser (Android 13 and later). It is never sent anywhere.
- **Web suggestions** (on by default) send the typed text to the chosen engine, DuckDuckGo at first, and to Google Play. A name in your contacts is not sent when Radar may read them. This is the launcher's only network use; off means none.

## Comms (notifications)
- The left panel: messages, notifications and alerts, by time, app, sender or conversation, with the app's own action buttons and inline reply.
- Groups and rules per app, sender, conversation or text: hide, mute, pin, clear by itself, priority.
- A history of up to 5,000 notifications kept on the phone until deleted, or none with Keep notification history off, and a timeline of what was opened and what arrived.
- An unread rail at the left edge of the home. The right side can hold recent apps, the dock, the drawer or a widget.

## Dock, profiles, displays
- An optional dock (Standard, Transparent, 3D shelf) with magnification; automatic items for running media and recent apps.
- **Profiles** carry the home, the dock and any settings groups chosen for them. App groups open several apps at once. Timed launches arrive as a notification.
- On an external display Liftoff opens its own **desktop surface** with windows, a dock and widgets; the phone can act as its trackpad and keyboard. Keyboard, mouse and controller work across the launcher.

## Settings
Six tabs (Home, Look, Apps, Radar, Side panel, System) with search and a floating live preview. Looks and `.liftofftheme` files, fonts per role, icon shapes and tints. Export and import of the whole setup, snapshots before big changes, reset with undo. The launcher's own text is translated into Spanish, French, German, Portuguese, Hindi, Chinese, Japanese and Arabic.

## If something goes wrong
A crash leads to a readable report that is shared only if you share it; two crashes in a row right after starting lead to a safe mode with a plain list of apps.

## Permissions
Each is optional, asked for when its feature is first used and explained first: notification access, usage access, contacts, microphone, folders, Do Not Disturb access, and notifications for the background motion gestures. If Android has stopped asking after two refusals, the button opens the page where it can be allowed.
