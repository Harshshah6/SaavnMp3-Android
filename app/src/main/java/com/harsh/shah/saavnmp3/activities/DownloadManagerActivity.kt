package com.harsh.shah.saavnmp3.activities

import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.harsh.shah.saavnmp3.ui.components.SecondaryIosScaffold
import com.harsh.shah.saavnmp3.ui.player.rememberPlayerUiState
import com.harsh.shah.saavnmp3.ui.screens.DownloadsScreen
import com.harsh.shah.saavnmp3.ui.theme.MelotuneIosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.StoragePermissionHelper
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TvFocusHelper

class DownloadManagerActivity : AppCompatActivity() {

    private var refreshSignal by mutableIntStateOf(0)
    private var permissionRequested = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (!StoragePermissionHelper.hasAccess(this)) {
            Toast.makeText(
                this,
                "Allow music & audio access to find downloaded songs",
                Toast.LENGTH_LONG
            ).show()
        }
        refreshSignal++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val collectionFolder = intent.getStringExtra("collection_folder")
        val collectionTitle = intent.getStringExtra("collection_title")

        setContent {
            MelotuneIosTheme {
                val context = LocalContext.current
                val isTv = remember { TvFocusHelper.isTvDevice(context) }
                val playerState = rememberPlayerUiState()
                val bottomPad = if (playerState.hasActiveTrack && !isTv) 100.dp else 28.dp

                SecondaryIosScaffold {
                    DownloadsScreen(
                        bottomPadding = bottomPad,
                        collectionFolder = collectionFolder,
                        collectionTitle = collectionTitle,
                        onRequestStoragePermission = {
                            permissionLauncher.launch(StoragePermissionHelper.requiredPermissions())
                        },
                        onBack = { finish() },
                        refreshSignal = refreshSignal
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!StoragePermissionHelper.hasAccess(this)) {
            if (!permissionRequested) {
                permissionRequested = true
                permissionLauncher.launch(StoragePermissionHelper.requiredPermissions())
            } else {
                refreshSignal++
            }
        } else {
            refreshSignal++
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
