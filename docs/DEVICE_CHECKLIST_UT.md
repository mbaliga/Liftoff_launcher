# Liftoff on an Ubuntu Touch phone: what to check

None of this has been done: there is no Ubuntu Touch phone here. The click is attached to the newest green run of the
`ubuntu-touch` workflow (`liftoff-ubuntu-touch-click`, kept 14 days). Note the phone and the system version with the answers.

1. Copy the click to the phone, open it with the OpenStore app or run `pkcon install-local --allow-untrusted liftoff.mbaliga_0.2.0_all.click`. It installs.
2. Open it. The first run shows three steps; the text is a comfortable size, not tiny. Swiping in from the left edge lets you pin it as step three says.
3. The home shows your own apps with their icons, about as many as Lomiri's drawer. If it says the phone refused, send the last lines of Ground Control and `journalctl -b | grep DENIED`.
4. Tap the front card of an app from the OpenStore. It opens.
5. Do the same with a system app (Camera, Browser). It opens. This is the least certain point.
6. Drag the arc and the globe. They follow the finger and settle.
7. Tap the search glyph. The keyboard comes up and does not cover the first result; two letters find an app.
8. Hold an app, add it to favourites, hide another one, choose the Paper theme. Close Liftoff, open it again. All three are still so.
9. Install any app from the OpenStore and return to Liftoff. The new app is in the list.
10. Turn the phone on its side. Nothing is cut off.
