package com.bos.sphere.feature.homewidgets.model

import kotlin.math.ceil

/** A widget's size in dp, as a launcher reports it. */
data class SizeDp(val width: Float, val height: Float)

/**
 * The layouts a widget can have. [TINY] is one sentence, [SMALL] one short wide row, [NARROW] a
 * stack for two-column widgets; [MEDIUM] and [LARGE] add content. [rank] orders them by how much
 * they show: SMALL and NARROW say the same in another shape.
 */
enum class Tier(val rank: Int) { TINY(0), SMALL(1), NARROW(1), MEDIUM(2), LARGE(3) }

/**
 * One layout and the smallest size (dp) its content needs at font scale 1: the key it is mapped
 * under. [textHeight] is the part of [minHeight] that is text (dp at font scale 1), which grows
 * with the user's font scale while padding, glyphs and 48 dp tap targets don't.
 */
data class TierKey(val tier: Tier, val minWidth: Float, val minHeight: Float, val textHeight: Float = 0f) {
    /** The height this layout needs at [fontScale] (never less than at 1×: smaller fonts only add room). */
    fun heightAt(fontScale: Float): Float = minHeight + textHeight * (fontScale - 1f).coerceAtLeast(0f)
}

/**
 * Liftoff's own home-screen widgets and the size each of their layouts needs. Sizes are content
 * minima, not cell counts: a launcher's cells differ by device, grid and orientation, so a widget
 * shows whichever layout its real size can hold. Rows and pads that take a tap are 48 dp tall.
 * A layout may have two keys, one for narrow and one for wide widgets, so that under the platform's
 * closest-fit rule a widget never loses content as it grows (`WidgetTiersTest`).
 *
 * Each key is (width, height, text height): the text height is the stacked text lines' share of
 * the height at font scale 1 (a line is about 1.33 × its sp size), so [WidgetTiers.atFontScale]
 * can make a larger font pick the next-smaller layout instead of clipping (see `layout/hw_*.xml`).
 */
enum class WidgetKind(val tiers: List<TierKey>) {
    /** The VAIO-gate clock: time; + date; + next alarm. The time autosizes, from 14 / 20 sp. */
    CLOCK(listOf(TierKey(Tier.SMALL, 100f, 40f, 19f), TierKey(Tier.MEDIUM, 110f, 90f, 44f), TierKey(Tier.LARGE, 110f, 150f, 95f))),

    /** Battery: level and time; + state; + bar; + time to full or power source, and temperature. */
    BATTERY(
        listOf(
            TierKey(Tier.TINY, 100f, 40f, 32f), TierKey(Tier.SMALL, 180f, 40f, 32f), TierKey(Tier.NARROW, 100f, 84f, 67f),
            TierKey(Tier.MEDIUM, 110f, 126f, 78f), TierKey(Tier.MEDIUM, 180f, 126f, 78f),
            TierKey(Tier.LARGE, 110f, 174f, 129f), TierKey(Tier.LARGE, 180f, 174f, 129f),
        ),
    ),

    /** Now playing: the app, state and time; + artist; + previous / play-pause / next. */
    NOW_PLAYING(
        listOf(
            TierKey(Tier.TINY, 100f, 40f, 32f), TierKey(Tier.SMALL, 180f, 44f, 35f), TierKey(Tier.NARROW, 100f, 90f, 70f),
            TierKey(Tier.MEDIUM, 180f, 102f, 72f), TierKey(Tier.LARGE, 180f, 172f, 80f),
        ),
    ),

    /**
     * Needs you: the total; + three apps with counts; + five. Medium: 10 dp padding × 2, the header
     * (19 + 4), three 48 dp rows with 4 dp gaps, and the footer (4 + 16) = 219 dp; large has two rows more.
     */
    NEEDS_YOU(
        listOf(
            TierKey(Tier.TINY, 100f, 40f, 32f), TierKey(Tier.SMALL, 180f, 44f, 35f),
            TierKey(Tier.NARROW, 100f, 92f, 75f), TierKey(Tier.NARROW, 180f, 130f, 75f),
            TierKey(Tier.MEDIUM, 180f, 219f, 35f), TierKey(Tier.LARGE, 180f, 326f, 35f),
        ),
    ),

    /**
     * App pads: two apps; four in a square; four in a row; six in two rows, with names. One row of pads
     * is the full widget height (no vertical padding), so 48 dp keeps each pad a 48 dp tap target.
     */
    PADS(listOf(TierKey(Tier.SMALL, 100f, 48f), TierKey(Tier.NARROW, 100f, 100f), TierKey(Tier.MEDIUM, 200f, 48f), TierKey(Tier.LARGE, 200f, 135f, 32f))),
    ;

    fun key(tier: Tier): TierKey = tiers.first { it.tier == tier }
}

object WidgetTiers {
    /** A widget with a state to report instead of data (access off, nothing playing, choose apps): the same for every kind. */
    val STATE = listOf(
        TierKey(Tier.TINY, 100f, 40f, 32f), TierKey(Tier.SMALL, 180f, 44f, 35f), TierKey(Tier.NARROW, 100f, 90f, 70f),
        TierKey(Tier.MEDIUM, 180f, 76f, 51f), TierKey(Tier.LARGE, 180f, 164f, 108f),
    )

    /**
     * The keys to hand the launcher at the system's [fontScale]: each height grows by its text
     * share, so at 1.3× or 2× a widget shows the layout its text still fits in. Liftoff redraws
     * when the font scale changes while its process runs; otherwise at the next redraw.
     */
    fun atFontScale(tiers: List<TierKey>, fontScale: Float): List<TierKey> =
        tiers.map { it.copy(minHeight = it.heightAt(fontScale), textHeight = 0f) }

    /**
     * Which layout a launcher shows at [size], by the platform's rule for size-mapped RemoteViews
     * (API 31+, `RemoteViews.findBestFitLayout`): among the layouts whose key fits inside the size,
     * the one closest to it; if none fits, the smallest. The platform does this itself; this copy
     * exists so the breakpoints can be checked against real cell sizes.
     */
    fun pick(tiers: List<TierKey>, size: SizeDp): Tier {
        val fitting = tiers.filter { fits(it, size) }
        if (fitting.isEmpty()) return tiers.minBy { it.minWidth * it.minHeight }.tier
        return fitting.minBy { sq(size.width - it.minWidth) + sq(size.height - it.minHeight) }.tier
    }

    private fun fits(key: TierKey, size: SizeDp): Boolean =
        ceil(key.minWidth) <= ceil(size.width) && ceil(key.minHeight) <= ceil(size.height)

    private fun sq(v: Float) = v * v
}
