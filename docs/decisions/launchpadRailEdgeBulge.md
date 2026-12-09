# launchpadRailEdgeBulge (wave 69): the left notifications rail used a plain rounded corner, not the notch's own curve

Source: owner screenshot (the top music-controls notch circled, the left-edge column of app icons with unread
badges circled) with the note: "I like the shape of the notch at the top that houses the music controls. Use the
same shape for the notifications panel on the left."

## What was wrong / identifying the target

The "notifications panel on the left" is `LaunchpadRail` (`Launchpad.kt`), the BB10-style peek rail pinned to the
left screen edge (`HomeScreen.kt:1349`) that shows up to 6 app icons, each with its own unread-count badge. It used
a plain `AbsoluteRoundedCornerShape(topRight = 22.dp, bottomRight = 22.dp)` - rounded on its free (right) side,
straight where it's flush to the screen edge. That's a different, simpler curve from the top notch's own bulge
(`NotchShape`/`EdgeBulgeShape`, traced from the owner's actual SVG sources in wave 60/25), which the owner
specifically asked to reuse.

(Ruled out before finding this: `GlanceEdges.kt`'s small edge tint/glow - not an icon list; the Dock's own badges,
which show only a plain dot or a sequential position number, never a per-app unread count like the screenshot's
3/3/2/2/1/1.)

## Decision: `EdgeBulgeShape`, the same curve the top notch and the Launchpad waiting indicator already use

```kotlin
.clip(EdgeBulgeShape(flare = 14f, corner = 8f))
```

in place of the `AbsoluteRoundedCornerShape`. `EdgeBulgeShape` is the existing vertical-edge twin of the top notch's
`NotchShape` (`core-design/EdgeBulgeShape.kt`) - already used by `WaitingIndicator.kt`'s own left-edge indicator
(`flare = 10f, corner = 6f`), so this isn't a new curve, just the rail picking up the one the rest of the left edge
already draws with. `flare + corner = 22` keeps the total reach into the flat body close to the old shape's own
22 dp corner radius.

## Verification

No existing test asserts the rail's shape (`LaunchpadTouchPathTest.kt` only exercises `LaunchpadRail`'s touch/open
behavior), so nothing needed updating there; `:feature-launchpad:testDebugUnitTest` is fully green after the change.

## Not done

- No device verification of how the curve actually looks against the rail's variable height (1-6 icons) - only
  confirmed the module compiles and its existing tests pass.
- No screenshot test added for the rail's new shape (unlike the dock capsule fix in the same wave) - the rail has
  no existing shot-test infrastructure to extend, and building one from scratch wasn't done here.
