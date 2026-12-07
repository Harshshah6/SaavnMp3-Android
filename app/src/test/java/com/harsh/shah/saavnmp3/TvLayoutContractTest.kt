package com.harsh.shah.saavnmp3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Contract tests for the dedicated Android TV UI.
 *
 * These run as plain JVM unit tests (no Robolectric): they parse the
 * `src/main/res` XML directly, so they catch the exact regression classes
 * this TV pass introduced — a phone layout id missing from its television
 * twin (null binding on TV), a reintroduced marquee, faint phone ripples on
 * TV controls, or an activity that stops routing remote media keys.
 * Unit tests execute with the working directory set to the `app/` module,
 * so `src/main/...` resolves without any Android framework.
 */
class TvLayoutContractTest {

    private val resDir = File("src/main/res")
    private val javaDir = File("src/main/java/com/harsh/shah/saavnmp3")
    private val tvActivities = listOf(
        "MainActivity",
        "MusicOverviewActivity",
        "SearchActivity",
        "ListActivity",
        "SavedLibrariesActivity",
        "SeeMoreActivity",
        "SettingsActivity",
        "ArtistProfileActivity"
    )

    private fun layoutIds(relativePath: String): Set<String> {
        val file = File(resDir, relativePath)
        assertTrue("missing resource under test: $relativePath", file.isFile)
        val ids = Regex("""@\+id/([A-Za-z0-9_]+)""")
            .findAll(file.readText())
            .map { it.groupValues[1] }
            .toSet()
        assertTrue("no ids found in $relativePath", ids.isNotEmpty())
        return ids
    }

    private fun layoutText(relativePath: String): String {
        val file = File(resDir, relativePath)
        assertTrue("missing resource under test: $relativePath", file.isFile)
        return file.readText()
    }

    private fun activitySource(name: String): String {
        val file = File(javaDir, "activities/$name.kt")
        assertTrue("missing activity under test: $name", file.isFile)
        return file.readText()
    }

    @Test
    fun tvHome_hasAllPhoneIds() {
        val phone = layoutIds("layout/activity_main.xml")
        val tv = layoutIds("layout-television/activity_main.xml")
        val tvLand = layoutIds("layout-land-television/activity_main.xml")
        assertEquals(
            "TV home is missing ids the phone layout binds",
            emptySet<String>(), phone - tv
        )
        assertEquals(
            "landscape TV home is missing ids the phone layout binds",
            emptySet<String>(), phone - tvLand
        )
    }

    @Test
    fun tvNowPlaying_hasAllPhoneIds() {
        // coverArtFrame is legacy (no code references it); everything else
        // bound by MusicOverviewActivity must exist in the TV twins.
        val phone = layoutIds("layout/activity_music_overview.xml") - "coverArtFrame"
        val tv = layoutIds("layout-television/activity_music_overview.xml")
        val tvLand = layoutIds("layout-land-television/activity_music_overview.xml")
        assertEquals(
            "TV Now Playing is missing ids the activity binds",
            emptySet<String>(), phone - tv
        )
        assertEquals(
            "landscape TV Now Playing is missing ids the activity binds",
            emptySet<String>(), phone - tvLand
        )
    }

    @Test
    fun tvCards_keepPhoneIds() {
        val cards = listOf(
            "activity_main_songs_item.xml",
            "activity_main_artists_item.xml",
            "activity_main_playlist_item.xml"
        )
        for (card in cards) {
            val phone = layoutIds("layout/$card")
            val tv = layoutIds("layout-television/$card")
            assertEquals(
                "TV card $card drops ids its adapter binds",
                emptySet<String>(), phone - tv
            )
        }
    }

    @Test
    fun tvCardFootprint_mathIsConsistent() {
        val dimens = layoutText("values-television/dimens.xml")
        val values = Regex("""<dimen name="([^"]+)">(\d+)dp</dimen>""")
            .findAll(dimens)
            .associate { it.groupValues[1] to it.groupValues[2].toInt() }
        fun dimen(name: String): Int =
            values[name] ?: throw AssertionError("missing television dimen: $name")
        assertEquals(
            "card width must equal visible card + side gaps",
            dimen("tv_card_visible_width") + 2 * dimen("tv_card_gap"),
            dimen("tv_card_width")
        )
        assertEquals(
            "visible card must equal artwork + side padding",
            dimen("tv_card_artwork") + 2 * dimen("tv_card_padding"),
            dimen("tv_card_visible_width")
        )
    }

    @Test
    fun tvNowPlaying_hasNoMarquee() {
        for (path in listOf(
            "layout-television/activity_music_overview.xml",
            "layout-land-television/activity_music_overview.xml"
        )) {
            assertTrue(
                "$path must not marquee (loop-restart stutter at 10-foot distance)",
                !layoutText(path).contains("marquee")
            )
        }
    }

    @Test
    fun tvNowPlaying_controlsUseFocusRing() {
        for (path in listOf(
            "layout-television/activity_music_overview.xml",
            "layout-land-television/activity_music_overview.xml"
        )) {
            val text = layoutText(path)
            assertTrue(
                "$path still uses the faint phone ripple",
                !text.contains("?attr/actionBarItemBackground") &&
                    !text.contains("selectableItemBackground")
            )
            assertTrue(
                "$path is missing the transport focus ring",
                text.contains("@drawable/tv_control_focus")
            )
            assertTrue(
                "$path is missing the play-button focus ring",
                text.contains("@drawable/tv_play_focus")
            )
        }
    }

    @Test
    fun tvActivities_routeMediaKeys() {
        for (name in tvActivities) {
            val source = activitySource(name)
            assertTrue(
                "$name does not route remote media keys",
                source.contains("override fun dispatchKeyEvent") &&
                    source.contains("TvFocusHelper.isTvDevice") &&
                    source.contains("handleMediaKeyEvent")
            )
        }
    }

    @Test
    fun tvFocusHelper_exposesFocusContract() {
        val file = File(javaDir, "utils/TvFocusHelper.kt")
        assertTrue("missing TvFocusHelper under test", file.isFile)
        val source = file.readText()
        assertTrue(source.contains("fun applyTvFocusScale"))
        assertTrue(source.contains("fun requestInitialFocus"))
        // findFirstFocusable must ignore views hidden inside GONE ancestors,
        // or initial focus silently lands on an invisible view.
        assertTrue(source.contains("isShown"))
    }
}
