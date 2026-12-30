package com.bos.sphere.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The stored choice of a Music visualizer (docs/decisions/musicVisualizers.md): kept per surface, never lost by switching kind, and safe against ids this build does not know. */
class VisualizerChoiceTest {
    private fun back(p: LauncherPrefs): LauncherPrefs { val sp = MapSharedPreferences(); LauncherPrefsStore(sp).writeAll(p); return LauncherPrefsStore(MapSharedPreferences(LinkedHashMap(sp.all))).prefs.value }

    @Test fun eachSurfaceKeepsItsOwn() {
        val p = LauncherPrefs(pagesSameAsGlance = false, musicHear = true)
            .withWallpaper(WallpaperSurface.Glance, Wallpaper(WallpaperKind.Music, music = VisualizerSpec(VisualizerStyle.Cells, VisualizerColours.Ember)))
            .withWallpaper(WallpaperSurface.Pages, Wallpaper(WallpaperKind.Music, music = VisualizerSpec(VisualizerStyle.Groove, VisualizerColours.Cover)))
        val b = back(p)
        assertEquals(WallpaperKind.Music, b.wallpaper(WallpaperSurface.Glance).kind)
        assertEquals(VisualizerSpec(VisualizerStyle.Cells, VisualizerColours.Ember), b.wallpaper(WallpaperSurface.Glance).music)
        assertEquals(VisualizerSpec(VisualizerStyle.Groove, VisualizerColours.Cover), b.wallpaper(WallpaperSurface.Pages).music)
        assertEquals(true, b.musicHear)
        val solid = b.withWallpaper(WallpaperSurface.Glance, b.rawWallpaper(WallpaperSurface.Glance).copy(kind = WallpaperKind.Solid))
        assertEquals("another kind keeps the choice", VisualizerStyle.Cells, back(solid).rawWallpaper(WallpaperSurface.Glance).music.style)
    }

    @Test fun nothingChangesForAnInstallThatNeverChoseOne() {
        val fresh = LauncherPrefsStore(MapSharedPreferences()).prefs.value
        assertEquals(WallpaperKind.Live, fresh.glanceWallpaperKind); assertEquals(VisualizerSpec(), fresh.glanceMusic)
        assertFalse("the sound is listened to only when asked for", fresh.musicHear)
        val odd = LauncherPrefsStore(MapSharedPreferences(linkedMapOf("wpGlanceMusic" to "from-the-future", "wpGlanceMusicInk" to "?"))).prefs.value
        assertEquals(VisualizerSpec(), odd.glanceMusic)
    }

    @Test fun idsAreUnique() {
        assertEquals(6, VisualizerStyle.entries.map { it.id }.toSet().size); assertEquals(VisualizerColours.entries.size, VisualizerColours.entries.map { it.id }.toSet().size)
    }
}
