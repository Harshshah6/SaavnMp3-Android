package com.harsh.shah.saavnmp3.activities

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.harsh.shah.saavnmp3.BaseApplicationClass
import com.harsh.shah.saavnmp3.network.NetworkChangeReceiver
import com.harsh.shah.saavnmp3.network.NetworkChangeReceiver.NetworkStatusListener
import com.harsh.shah.saavnmp3.network.ServerConfig
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.ui.components.LiquidFloatingTabBar
import com.harsh.shah.saavnmp3.ui.components.LiquidGlassScaffold
import com.harsh.shah.saavnmp3.ui.components.LiquidMiniPlayer
import com.harsh.shah.saavnmp3.ui.components.LiquidQueueSheet
import com.harsh.shah.saavnmp3.ui.components.MainNavTab
import com.harsh.shah.saavnmp3.ui.player.openNowPlaying
import com.harsh.shah.saavnmp3.ui.player.rememberPlayerUiState
import com.harsh.shah.saavnmp3.ui.screens.DownloadsScreen
import com.harsh.shah.saavnmp3.ui.screens.HomeScreen
import com.harsh.shah.saavnmp3.ui.screens.LibraryScreen
import com.harsh.shah.saavnmp3.ui.screens.SearchScreen
import com.harsh.shah.saavnmp3.ui.screens.SettingsScreen
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.ui.theme.MelotuneIosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.StoragePermissionHelper
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TvFocusHelper
import com.harsh.shah.saavnmp3.utils.UpdateUtil
import com.kyant.shapes.Capsule
import java.io.BufferedReader
import java.io.InputStreamReader

class MainActivity : AppCompatActivity() {

    private var requestStoragePermission: ActivityResultLauncher<Array<String>>? = null
    private var currentThemeConfig: String? = null
    private var lastServerConfigRevision: Int? = null
    private var isOfflineBanner by mutableStateOf(false)
    private var refreshSignal by mutableIntStateOf(0)
    private var themeRevision by mutableIntStateOf(0)

    private val requestPermissionLauncher =
        registerForActivityResult(RequestPermission()) { _: Boolean? -> }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val spm = SharedPreferenceManager.getInstance(this)
                val savedLibrariesObj = spm.savedLibrariesData
                val exportMap = HashMap<String, Any?>()
                exportMap["saved_libraries"] = savedLibrariesObj

                val detailsMap = HashMap<String, String>()
                savedLibrariesObj?.lists?.forEach { lib ->
                    if (lib != null && lib.id != null) {
                        val detailJson = spm.getJson(lib.id)
                        if (!detailJson.isNullOrEmpty()) {
                            detailsMap[lib.id] = detailJson
                        }
                    }
                }
                exportMap["libraries_details"] = detailsMap

                val exportJson = Gson().toJson(exportMap)
                contentResolver.openOutputStream(uri)?.use { it.write(exportJson.toByteArray()) }
                Toast.makeText(this, "Library exported successfully", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.openInputStream(uri)?.use { inputStream ->
                    val reader = BufferedReader(InputStreamReader(inputStream))
                    val importJson = reader.readText()
                    val gson = Gson()
                    val mapType = object : TypeToken<HashMap<String, Any?>>() {}.type
                    val importMap = gson.fromJson<HashMap<String, Any?>>(importJson, mapType)

                    val savedLibrariesJson = gson.toJson(importMap["saved_libraries"])
                    val importedSavedLibraries = gson.fromJson(savedLibrariesJson, SavedLibraries::class.java)

                    val detailsJson = gson.toJson(importMap["libraries_details"])
                    val detailsType = object : TypeToken<HashMap<String, String>>() {}.type
                    val importedDetails = gson.fromJson<HashMap<String, String>>(detailsJson, detailsType)

                    val spm = SharedPreferenceManager.getInstance(this)
                    val currentSaved = spm.savedLibrariesData ?: SavedLibraries(ArrayList())
                    val currentLists = currentSaved.lists ?: ArrayList()

                    importedSavedLibraries?.lists?.forEach { importedLib ->
                        if (importedLib != null && importedLib.id != null) {
                            if (currentLists.none { it?.id == importedLib.id }) {
                                currentLists.add(importedLib)
                            }
                            val detailJson = importedDetails?.get(importedLib.id)
                            if (!detailJson.isNullOrEmpty()) {
                                spm.putJson(importedLib.id, detailJson)
                            }
                        }
                    }
                    spm.savedLibrariesData = SavedLibraries(currentLists)
                    refreshSignal++
                    Toast.makeText(this, "Library imported successfully", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                Toast.makeText(this, "Import failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val networkChangeReceiver = NetworkChangeReceiver(object : NetworkStatusListener {
        override fun onNetworkConnected() {
            if (isOfflineBanner) {
                isOfflineBanner = false
                refreshSignal++
            }
        }

        override fun onNetworkDisconnected() {
            isOfflineBanner = true
        }
    })

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        currentThemeConfig = ThemeManager.getThemeConfig(this)
        lastServerConfigRevision = ServerConfig.revision(this)
        BaseApplicationClass.currentActivity = this
        BaseApplicationClass.updateTheme()

        askNotificationPermission()

        requestStoragePermission =
            registerForActivityResult(RequestMultiplePermissions()) { result ->
                if (result.containsValue(false)) {
                    Toast.makeText(this, "Storage Permission Denied", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Storage Permission Granted", Toast.LENGTH_SHORT).show()
                    refreshSignal++
                }
            }

        if (!StoragePermissionHelper.hasAccess(this)) {
            requestStoragePermission?.launch(StoragePermissionHelper.requiredPermissions())
        }

        UpdateUtil.checkForUpdates(this)

        setContent {
            // Re-compose theme immediately when SettingsScreen updates theme/palette/AMOLED
            val activeThemeRevision = themeRevision
            val darkOverride = remember(activeThemeRevision) {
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
                var selectedTab by remember { mutableStateOf(MainNavTab.Home) }
                var showQueueSheet by remember { mutableStateOf(false) }

                androidx.compose.runtime.DisposableEffect(selectedTab) {
                    val callback = object : OnBackPressedCallback(selectedTab != MainNavTab.Home) {
                        override fun handleOnBackPressed() {
                            selectedTab = MainNavTab.Home
                        }
                    }
                    onBackPressedDispatcher.addCallback(this@MainActivity, callback)
                    onDispose { callback.remove() }
                }

                // Space reserved below scrolling content so items clear floating mini player + tab bar
                val bottomPadding = if (playerState.hasActiveTrack && !isTv) 174.dp else 104.dp

                val saveableStateHolder = rememberSaveableStateHolder()
                LiquidGlassScaffold(
                    overlay = { backdrop ->
                        // Offline pill banner
                        AnimatedVisibility(
                            visible = isOfflineBanner,
                            enter = slideInVertically { -it } + fadeIn(),
                            exit = slideOutVertically { -it } + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(top = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(Capsule())
                                    .background(IosTheme.colors.destructive.copy(alpha = 0.92f))
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.height(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "No Internet Connection",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }

                        // Floating iOS 26 Mini Player + Liquid Glass Tab Bar stack
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AnimatedVisibility(
                                visible = playerState.hasActiveTrack && !isTv,
                                enter = slideInVertically { it } + fadeIn(),
                                exit = slideOutVertically { it } + fadeOut()
                            ) {
                                LiquidMiniPlayer(
                                    title = playerState.title,
                                    artist = playerState.description,
                                    imageUrl = playerState.imageUrl,
                                    isPlaying = playerState.isPlaying,
                                    progressFraction = playerState.progressFraction,
                                    onOpenNowPlaying = { openNowPlaying(context, playerState.musicId, true) },
                                    onTogglePlayPause = { MusicPlayerManager.togglePlayPause() },
                                    onNext = { MusicPlayerManager.nextTrack() },
                                    onPrev = { MusicPlayerManager.prevTrack() },
                                    onOpenQueue = { showQueueSheet = true },
                                    backdrop = backdrop
                                )
                            }

                            LiquidFloatingTabBar(
                                selectedTab = selectedTab,
                                onSelectTab = { selectedTab = it },
                                backdrop = backdrop
                            )
                        }

                        if (showQueueSheet) {
                            LiquidQueueSheet(
                                onDismiss = { showQueueSheet = false },
                                backdrop = backdrop
                            )
                        }
                    }
                ) { _ ->
                    Crossfade(
                        targetState = selectedTab,
                        animationSpec = tween(220),
                        label = "main_tab_crossfade",
                        modifier = Modifier.fillMaxSize()
                    ) { tab ->
                        saveableStateHolder.SaveableStateProvider(tab.name) {
                            when (tab) {
                                MainNavTab.Home -> HomeScreen(
                                    bottomPadding = bottomPadding,
                                    onOpenSearchTab = { selectedTab = MainNavTab.Search },
                                    refreshSignal = refreshSignal
                                )

                                MainNavTab.Search -> SearchScreen(
                                    bottomPadding = bottomPadding
                                )

                                MainNavTab.Library -> LibraryScreen(
                                    bottomPadding = bottomPadding,
                                    onImportLibrary = { importLauncher.launch(arrayOf("application/json")) },
                                    onExportLibrary = { exportLauncher.launch("melotune_library.json") },
                                    refreshSignal = refreshSignal
                                )

                                MainNavTab.Downloads -> DownloadsScreen(
                                    bottomPadding = bottomPadding,
                                    onRequestStoragePermission = {
                                        requestStoragePermission?.launch(StoragePermissionHelper.requiredPermissions())
                                    },
                                    refreshSignal = refreshSignal
                                )

                                MainNavTab.Settings -> SettingsScreen(
                                    bottomPadding = bottomPadding,
                                    onThemeChanged = {
                                        currentThemeConfig = ThemeManager.getThemeConfig(this@MainActivity)
                                        themeRevision++
                                        BaseApplicationClass.updateTheme()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        BaseApplicationClass.currentActivity = this
        NetworkChangeReceiver.registerReceiver(this, networkChangeReceiver)
        refreshSignal++

        val serverRevision = ServerConfig.revision(this)
        val previousRevision = lastServerConfigRevision
        if (previousRevision != null && previousRevision != serverRevision) {
            lastServerConfigRevision = serverRevision
            refreshSignal++
        } else if (previousRevision == null) {
            lastServerConfigRevision = serverRevision
        }

        val config = ThemeManager.getThemeConfig(this)
        if (currentThemeConfig != null && currentThemeConfig != config) {
            currentThemeConfig = config
            themeRevision++
        }
    }

    override fun onPause() {
        super.onPause()
        NetworkChangeReceiver.unregisterReceiver(this, networkChangeReceiver)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (TvFocusHelper.isTvDevice(this) &&
            TvFocusHelper.handleMediaKeyEvent(event, MusicPlayerManager.player)
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    companion object {
        private const val TAG = "MainActivity"

        fun calculateNoOfColumns(context: Context, columnWidthDp: Float): Int {
            val displayMetrics = context.resources.displayMetrics
            val screenWidthDp = displayMetrics.widthPixels / displayMetrics.density
            return (screenWidthDp / columnWidthDp + 0.5).toInt()
        }
    }
}
