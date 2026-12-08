package com.harsh.shah.saavnmp3.activities

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.harsh.shah.saavnmp3.ui.components.SecondaryIosScaffold
import com.harsh.shah.saavnmp3.ui.player.rememberPlayerUiState
import com.harsh.shah.saavnmp3.ui.screens.SearchScreen
import com.harsh.shah.saavnmp3.ui.theme.MelotuneIosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TvFocusHelper

class SearchActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            MelotuneIosTheme {
                val context = LocalContext.current
                val isTv = remember { TvFocusHelper.isTvDevice(context) }
                val playerState = rememberPlayerUiState()
                val bottomPad = if (playerState.hasActiveTrack && !isTv) 100.dp else 28.dp

                SecondaryIosScaffold {
                    SearchScreen(
                        bottomPadding = bottomPad,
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
}
