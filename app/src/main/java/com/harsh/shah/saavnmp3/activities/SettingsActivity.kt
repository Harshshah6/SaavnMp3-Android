package com.harsh.shah.saavnmp3.activities

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.harsh.shah.saavnmp3.BaseApplicationClass
import com.harsh.shah.saavnmp3.ui.components.SecondaryIosScaffold
import com.harsh.shah.saavnmp3.ui.player.rememberPlayerUiState
import com.harsh.shah.saavnmp3.ui.screens.SettingsScreen
import com.harsh.shah.saavnmp3.ui.theme.MelotuneIosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TvFocusHelper

class SettingsActivity : AppCompatActivity() {

    private var themeRevision by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        enableEdgeToEdge()
        super.onCreate(null)

        setContent {
            val activeRev = themeRevision
            val darkOverride = remember(activeRev) {
                when (ThemeManager.getThemeMode(this)) {
                    "dark" -> true
                    "light" -> false
                    else -> null
                }
            }
            MelotuneIosTheme(darkOverride = darkOverride) {
                val context = LocalContext.current
                val isTv = remember { TvFocusHelper.isTvDevice(context) }
                val playerState = rememberPlayerUiState()
                val bottomPad = if (playerState.hasActiveTrack && !isTv) 104.dp else 28.dp

                SecondaryIosScaffold {
                    SettingsScreen(
                        bottomPadding = bottomPad,
                        onThemeChanged = {
                            themeRevision++
                            BaseApplicationClass.updateTheme()
                        },
                        onBack = { finish() }
                    )
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (TvFocusHelper.isTvDevice(this) &&
            TvFocusHelper.handleMediaKeyEvent(event, MusicPlayerManager.player)
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    class SettingsSharedPrefManager(context: Context) {
        var sharedPreferences: SharedPreferences = context.getSharedPreferences("settings", MODE_PRIVATE)

        var downloadOverCellular: Boolean
            get() = sharedPreferences.getBoolean("download_over_cellular", true)
            set(value) {
                sharedPreferences.edit { putBoolean("download_over_cellular", value) }
            }

        var highQualityTrack: Boolean
            get() = sharedPreferences.getBoolean("high_quality_track", true)
            set(value) {
                sharedPreferences.edit { putBoolean("high_quality_track", value) }
            }

        var storeInCache: Boolean
            get() = sharedPreferences.getBoolean("store_in_cache", true)
            set(value) {
                sharedPreferences.edit { putBoolean("store_in_cache", value) }
            }

        var explicit: Boolean
            get() = sharedPreferences.getBoolean("explicit", true)
            set(value) {
                sharedPreferences.edit { putBoolean("explicit", value) }
            }

        var playInBackground: Boolean
            get() = sharedPreferences.getBoolean("play_in_background", true)
            set(value) {
                sharedPreferences.edit { putBoolean("play_in_background", value) }
            }

        var downloadFormat: String
            get() = sharedPreferences.getString("download_format", "m4a") ?: "m4a"
            set(value) {
                sharedPreferences.edit { putString("download_format", value) }
            }

        var theme: String?
            get() = sharedPreferences.getString("theme", "system")
            set(theme) {
                sharedPreferences.edit { putString("theme", theme) }
            }

        var gesturesEnabled: Boolean
            get() = sharedPreferences.getBoolean("player_gestures", true)
            set(value) {
                sharedPreferences.edit { putBoolean("player_gestures", value) }
            }

        var tapAlbumLyricsToggle: Boolean
            get() = sharedPreferences.getBoolean("tap_album_lyrics_toggle", true)
            set(value) {
                sharedPreferences.edit { putBoolean("tap_album_lyrics_toggle", value) }
            }

        var autoplayOnCarConnect: Boolean
            get() = sharedPreferences.getBoolean("autoplay_on_car_connect", false)
            set(value) {
                sharedPreferences.edit { putBoolean("autoplay_on_car_connect", value) }
            }
    }
}
