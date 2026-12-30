# ebbflowNow: the calm style and the living wallpaper can follow Ebbflow

Source: owner request, verbatim (30 Dec 2026): "Liftoff to consume Ebbflow so wallpaper/calm alerts can also be configured for eeg signal interpretation."

## What it reads

`rhythm-now/1` (`docs/RHYTHM_NOW.md` in mbaliga/Shared-Libraries-asoc): one word (concentrating, in between, resting, can't tell) and one number, 0 like the person's own rest to 100 like their own concentrating. Never the headset's signal. On the phone only, no network, nothing stored. The library (`com.asystemofcells.rhythmnow`, four Java files in `core-data/src/main/java`) is copied unchanged.

The person allows it twice: here by choosing it, and in Ebbflow, which answers only while Liftoff is switched on there. The manifest permission `READ_RHYTHM_NOW` is a normal one that only puts Liftoff on Ebbflow's list.

## Where it shows (all off until chosen)

- **Calm styles > Show > Concentration.** The same four ambient styles, the same alpha cap. The accent goes from the Idle colour to the High colour and gets a little stronger and longer as concentration deepens. `IndicatorSeverity` is always healthy for it and `IndicatorColors.forMetric` never touches the Low or Middle colour: resting is not a fault, so there is no amber, red or pulse. No reading = one still, neutral frame, like airplane mode.
- **Live wallpaper > Brightness follows > Dims as I concentrate / Brightens as I concentrate.** Both ways, because which one helps is the person's call. Never below 35% (battery and signal go to 12%; this one moves far more often). No reading = full brightness.
- **Calm styles > Concentration from Ebbflow.** What Ebbflow says now, and a button to its page.

Everything drifts over 4 s (`Concentration.EASE_MS`); under reduced motion the calm style changes without the drift. A made-up headset is called "Sample data" on that page and at the bottom of the home while it drives something.

## How far to trust it

The reading is a guess at effort, checked only against the person's own taught examples, and not yet on a real headset. That is why it can only colour or dim something, and never warns.

## Not done

The music visualizer wallpapers (their own branch) have a `WallpaperDrive` that takes a 0 to 1 level. Once both are in, `WallpaperDrive.publish("ebbflow", level)` from the home's reading is all that is missing.
