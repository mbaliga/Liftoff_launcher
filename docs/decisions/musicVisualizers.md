# Music visualizer wallpapers (HOM-16, NFR-05, NFR-14, NFR-15, CFG-07)

**Owner:** "Liftoff to also allow dynamic wallpapers like Windows media player visualizations of old."

## 1. A sixth kind in the one picker
`WallpaperKind.Music` ("Music visualizer", id `music`) joins the five kinds of [wallpaper.md](wallpaper.md), for Glance and for Pages. There is no second picker, and nothing from the gallery removed in wave 15 comes back. Each surface has its own design and colours (`wpGlanceMusic`, `wpGlanceMusicInk`, `wpPagesMusic`, `wpPagesMusicInk`); hearing the music (`musicHear`) and the Intensity are shared. All are ordinary prefs: exported, in Studio's schema, reset with the page.

Six original designs (`MusicPainters.kt`), drawn in code on the plain Android canvas. No Windows Media Player preset, name or artwork was used.

| Design | What it is |
| --- | --- |
| Gantry | Bars that rise from the bottom like a launch tower, each with a cap that falls slowly |
| Slipstream (default) | A few ribbons that bend with the wave of the sound |
| Wormhole | A tunnel; every ring keeps the shape the music had when it was born and flies past |
| Globe | A turning globe of points that lifts where the music is |
| Groove | A record seen from close by, the last seconds written in its groove |
| Cells | Plant tissue; each cell lights with its own part of the sound and a beat spreads outwards |

Colours: Accent (the theme's), Ember, Tide, Mono, Album cover (read from the playing track's art, which needs notification access as the music line does; otherwise the accent).

## 2. How it hears the music
| Route | Asks for | Verdict |
| --- | --- | --- |
| `Visualizer` on the phone's output mix (session 0) | Microphone (`RECORD_AUDIO`, already declared for voice entry) and `MODIFY_AUDIO_SETTINGS` (granted at install, never shown) | **Used.** No screen-capture dialog and no foreground service. Android guards the output mix with the microphone permission although the microphone itself is not used |
| `AudioPlaybackCapture` (screen capture) | The capture dialog each time, a running notification | Not used: asks for much more, and players may opt out, Spotify among them |
| `isMusicActive` and the playback callback | Nothing | **Used without the permission**: says only that something plays |

- "Move to the sound" is **off until the owner turns it on**. Turning it on shows Liftoff's own explanation first (`GrantKind.Music`), then the system's question. A no, or a later withdrawal in Settings, puts the switch back to off and the wallpaper keeps working.
- Off: while something plays, a steady made-up movement (`GuidedMusic`), different for every track. It is not in time with the music and the setting says so.
- On: short snapshots of the wave (1024 samples, 8 bit) are turned into 32 bands, a level and beats in memory, and overwritten by the next one. Nothing is recorded, stored or sent.
- If the phone hands over only silence while music plays (some headphone and hi-res paths bypass the mix), it falls back to the steady movement after 4 seconds.
- With nothing playing it settles within a few seconds into a quiet still picture.

## 3. Battery
- It runs only while the launcher is resumed and focused; the sound is let go at once when it is not. A home behind another app, or a locked phone, draws nothing and listens to nothing.
- 30 frames a second. In battery saver 15, with fewer lines and no glow or grain.
- Settled with nothing playing: no frames and no timers, until playback or an outside level wakes it.
- Drawing only: a frame never recomposes, and the painters allocate nothing per frame.

## 4. Reading, motion and flashes
- Clock and labels: the same check as the signal wallpapers (`HomeLegibility`, sampled from the real painter at two loud moments) adds a scrim where text needs it, so text keeps AA in the dark and light themes.
- Reduced motion, Radar, thumbnails and the Settings backdrop show one still picture and touch no audio.
- Beats are at least 0.34 s apart, so nothing brightens more than three times a second.

## 5. Steering it from outside
`WallpaperDrive.publish(source, level)` (core-signals) lets another part of Liftoff scale the movement and the light, 0 calm to 1 lively; with nothing playing it moves the wallpaper alone. A level older than 10 seconds is ignored. It is meant for a reading another app shares with permission, such as Ebbflow's. **Nothing publishes to it yet**, and the publisher owns its own setting and permission.

## 6. Liftoff Studio
Studio lists the new kind with its settings and draws one still, simplified moment of each design.

## Undo
Remove the `Music` entry, its prefs, the `Music*` files, `GrantKind.Music` and `MODIFY_AUDIO_SETTINGS`. A stored `music` kind then reads as the default (Signal wallpaper), as any unknown id does.

## Only a phone can show
Robolectric has no audio output, so the sound path is tested with made-up input. On a phone: that `Visualizer` hears each player, whether Android shows its green microphone dot, the delay behind the sound, headphones, Bluetooth and hi-res output, smoothness, and battery use.
