package com.harsh.shah.saavnmp3

import com.harsh.shah.saavnmp3.utils.PlayerAppearancePrefs
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerAppearanceAndScrobbleTest {

    @Test
    fun playerAppearancePrefs_parsesValidAndDefaultsGracefully() {
        assertEquals(
            PlayerAppearancePrefs.BackdropStyle.AMBIENT_MESH,
            PlayerAppearancePrefs.parseBackdropStyle(null)
        )
        assertEquals(
            PlayerAppearancePrefs.BackdropStyle.AMBIENT_MESH,
            PlayerAppearancePrefs.parseBackdropStyle("nonexistent")
        )
        assertEquals(
            PlayerAppearancePrefs.BackdropStyle.BLURRED_ART,
            PlayerAppearancePrefs.parseBackdropStyle("blurred_art")
        )
        assertEquals(
            PlayerAppearancePrefs.BackdropStyle.PURE_BLACK,
            PlayerAppearancePrefs.parseBackdropStyle("pure_black")
        )

        assertEquals(
            PlayerAppearancePrefs.CoverStyle.ROUNDED_SOFT,
            PlayerAppearancePrefs.parseCoverStyle("")
        )
        assertEquals(
            PlayerAppearancePrefs.CoverStyle.SPINNING_VINYL,
            PlayerAppearancePrefs.parseCoverStyle("spinning_vinyl")
        )
        assertEquals(999f, PlayerAppearancePrefs.CoverStyle.SPINNING_VINYL.cornerDp)
    }
}
