package com.bos.sphere.core.data

/**
 * The Music visualizer wallpaper (docs/decisions/musicVisualizers.md): six original drawings that move with the music, one picked per surface, in one of five
 * colour sets. Which drawing hears what is feature-grid's business (`MusicPainters`); this is only the choice, stored by id.
 */
enum class VisualizerStyle(val id: String, val label: String) {
    /** Bars: columns of slanted rungs that climb with the pitch, and a rung left hanging at the last peak. */
    Gantry("gantry", "Gantry"),
    /** Ribbons: bands of fine lines that twist and swell. */
    Slipstream("slipstream", "Slipstream"),
    /** A tunnel: every ring keeps the shape the music had when it was born, and flies past. */
    Wormhole("wormhole", "Wormhole"),
    /** Particles: a turning globe of points that lifts where the music is. */
    Globe("globe", "Globe"),
    /** A record seen from close by: the last seconds of the music written in its groove. */
    Groove("groove", "Groove"),
    /** Plant tissue: every cell lights with its own part of the sound, and the beat spreads through. */
    Cells("cells", "Cells");

    companion object {
        val DEFAULT = Slipstream
        fun forId(id: String?): VisualizerStyle? = entries.firstOrNull { it.id == id }
    }
}

/** The colours a visualizer is drawn in. [Accent] follows the theme; [Cover] follows the playing album's cover (needs notification access, else the accent). */
enum class VisualizerColours(val id: String, val label: String) {
    Accent("accent", "Accent"),
    Ember("ember", "Ember"),
    Tide("tide", "Tide"),
    Mono("mono", "Mono"),
    Cover("cover", "Album cover");

    companion object {
        val DEFAULT = Accent
        fun forId(id: String?): VisualizerColours? = entries.firstOrNull { it.id == id }
    }
}

data class VisualizerSpec(val style: VisualizerStyle = VisualizerStyle.DEFAULT, val colours: VisualizerColours = VisualizerColours.DEFAULT)
