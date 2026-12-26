package com.harsh.shah.saavnmp3.activities

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.BaseApplicationClass
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.adapters.ActivityMainAlbumItemAdapter
import com.harsh.shah.saavnmp3.adapters.ActivityMainArtistsItemAdapter
import com.harsh.shah.saavnmp3.adapters.ActivityMainChartAdapter
import com.harsh.shah.saavnmp3.adapters.ActivityMainPlaylistAdapter
import com.harsh.shah.saavnmp3.adapters.ActivityMainPopularSongs
import com.harsh.shah.saavnmp3.adapters.SavedLibrariesAdapter
import com.harsh.shah.saavnmp3.databinding.ActivityMainBinding
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.NetworkChangeReceiver
import com.harsh.shah.saavnmp3.network.NetworkChangeReceiver.NetworkStatusListener
import com.harsh.shah.saavnmp3.network.ServerConfig
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.AlbumsSearch
import com.harsh.shah.saavnmp3.records.ArtistsSearch
import com.harsh.shah.saavnmp3.records.ChartsResponse
import com.harsh.shah.saavnmp3.records.PlaylistsSearch
import com.harsh.shah.saavnmp3.records.SongSearch
import com.harsh.shah.saavnmp3.records.TrendingSongsResponse
import com.harsh.shah.saavnmp3.utils.AutoBackupManager
import com.harsh.shah.saavnmp3.utils.MiniPlayerHelper
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.StoragePermissionHelper
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.UpdateUtil
import com.harsh.shah.saavnmp3.utils.attachSnapHelper
import com.harsh.shah.saavnmp3.utils.BottomNavHelper
import java.util.Calendar
import me.everything.android.ui.overscroll.OverScrollDecoratorHelper
import org.json.JSONException
import org.json.JSONObject

class MainActivity : AppCompatActivity() {
    private var requestStoragePermission: ActivityResultLauncher<Array<String>>? = null
    private val TAG = "MainActivity"
    private var binding: ActivityMainBinding? = null
    private var baseApplicationClass: BaseApplicationClass? = null
    val songs: MutableList<AlbumItem?> = ArrayList()
    val artists: MutableList<ArtistsSearch.Data.Results?> = ArrayList()
    val albums: MutableList<AlbumItem?> = ArrayList()
    val playlists: MutableList<AlbumItem?> = ArrayList()
    val trendingSongs: MutableList<AlbumItem?> = ArrayList()
    val charts: MutableList<AlbumItem?> = ArrayList()

    var networkChangeReceiver: NetworkChangeReceiver =
        NetworkChangeReceiver(object : NetworkStatusListener {
            override fun onNetworkConnected() {
                if (songs.isEmpty() || artists.isEmpty() || albums.isEmpty() || playlists.isEmpty() || trendingSongs.isEmpty() || charts.isEmpty()) showData()
            }

            override fun onNetworkDisconnected() {
                if (songs.isEmpty() || artists.isEmpty() || albums.isEmpty() || playlists.isEmpty() || trendingSongs.isEmpty() || charts.isEmpty()) showOfflineData()
                Snackbar.make(binding!!.getRoot(), "No Internet Connection", Snackbar.LENGTH_LONG)
                    .show()
            }
        })


    private var currentThemeConfig: String? = null
    private var lastServerConfigRevision: Int? = null
    private var currentTab = BottomNavHelper.Tab.HOME

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        currentThemeConfig = ThemeManager.getThemeConfig(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding!!.getRoot())
        com.harsh.shah.saavnmp3.utils.EdgeToEdgeHelper.enableForTabScreen(
            this,
            findViewById(R.id.toolbar),
            findViewById(R.id.bottom_nav)
        )
        MiniPlayerHelper.initMiniPlayer(this)

        baseApplicationClass = applicationContext as BaseApplicationClass?
        BaseApplicationClass.currentActivity = this
        BaseApplicationClass.updateTheme()

        val isTv = com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this)
        if (isTv) {
            // TV UX: use a top navigation row of standard focusable views instead of phone bottom nav.
            setupTvNavigation()
        }
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!isTv && currentTab != BottomNavHelper.Tab.HOME) {
                    switchToTab(BottomNavHelper.Tab.HOME)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
        BottomNavHelper.setup(
            activity = this,
            activeTab = BottomNavHelper.Tab.HOME,
            onTabSelected = if (!isTv) { tab ->
                switchToTab(tab)
                true
            } else null,
            onReselected = {
                if (currentTab == BottomNavHelper.Tab.HOME) {
                    (binding?.refreshLayout?.getChildAt(0) as? androidx.core.widget.NestedScrollView)
                        ?.smoothScrollTo(0, 0)
                }
            }
        )
        updateHomeGreeting()
        findViewById<View>(R.id.home_hero_stats_btn)?.setOnClickListener {
            startActivity(Intent(this, ListeningStatsActivity::class.java))
        }



        val span: Int = calculateNoOfColumns(this, 200f)
        binding!!.playlistRecyclerView.setLayoutManager(GridLayoutManager(this, span))

        binding!!.trendingRecyclerView.setLayoutManager(
            LinearLayoutManager(
                this,
                LinearLayoutManager.HORIZONTAL,
                false
            )
        )
        binding!!.chartsRecyclerView.setLayoutManager(
            LinearLayoutManager(
                this,
                LinearLayoutManager.HORIZONTAL,
                false
            )
        )
        binding!!.popularSongsRecyclerView.setLayoutManager(
            LinearLayoutManager(
                this,
                LinearLayoutManager.HORIZONTAL,
                false
            )
        )
        binding!!.popularArtistsRecyclerView.setLayoutManager(
            LinearLayoutManager(
                this,
                LinearLayoutManager.HORIZONTAL,
                false
            )
        )
        binding!!.popularAlbumsRecyclerView.setLayoutManager(
            LinearLayoutManager(
                this,
                LinearLayoutManager.HORIZONTAL,
                false
            )
        )
        binding!!.savedRecyclerView.setLayoutManager(
            LinearLayoutManager(
                this,
                LinearLayoutManager.HORIZONTAL,
                false
            )
        )

        binding!!.recommendedRecyclerView.setLayoutManager(
            LinearLayoutManager(
                this,
                LinearLayoutManager.HORIZONTAL,
                false
            )
        )

        // Snap helpers — smooth magnetic scroll on all horizontal lists
        binding!!.recommendedRecyclerView.attachSnapHelper()
        binding!!.trendingRecyclerView.attachSnapHelper()
        binding!!.chartsRecyclerView.attachSnapHelper()
        binding!!.popularSongsRecyclerView.attachSnapHelper()
        binding!!.popularArtistsRecyclerView.attachSnapHelper()
        binding!!.popularAlbumsRecyclerView.attachSnapHelper()
        binding!!.savedRecyclerView.attachSnapHelper()

        binding!!.recommendedRecyclerView.let {
            OverScrollDecoratorHelper.setUpOverScroll(
                it,
                OverScrollDecoratorHelper.ORIENTATION_HORIZONTAL
            )
        }
        OverScrollDecoratorHelper.setUpOverScroll(
            binding!!.popularSongsRecyclerView,
            OverScrollDecoratorHelper.ORIENTATION_HORIZONTAL
        )
        OverScrollDecoratorHelper.setUpOverScroll(
            binding!!.trendingRecyclerView,
            OverScrollDecoratorHelper.ORIENTATION_HORIZONTAL
        )
        OverScrollDecoratorHelper.setUpOverScroll(
            binding!!.chartsRecyclerView,
            OverScrollDecoratorHelper.ORIENTATION_HORIZONTAL
        )
        OverScrollDecoratorHelper.setUpOverScroll(
            binding!!.popularArtistsRecyclerView,
            OverScrollDecoratorHelper.ORIENTATION_HORIZONTAL
        )
        OverScrollDecoratorHelper.setUpOverScroll(
            binding!!.popularAlbumsRecyclerView,
            OverScrollDecoratorHelper.ORIENTATION_HORIZONTAL
        )
        OverScrollDecoratorHelper.setUpOverScroll(
            binding!!.savedRecyclerView,
            OverScrollDecoratorHelper.ORIENTATION_HORIZONTAL
        )

        binding!!.refreshLayout.setOnRefreshListener {
            showShimmerData()
            showData()
            binding!!.refreshLayout.isRefreshing = false
        }

        showShimmerData()
        //showOfflineData()
        showData()
        lastServerConfigRevision = ServerConfig.revision(this)

        showSavedLibrariesData()
        Thread { AutoBackupManager.runAutoBackupIfDue(applicationContext) }.start()

        if (isTv) {
            // TV: give the D-pad a visible starting point once rows exist.
            binding!!.getRoot().post {
                com.harsh.shah.saavnmp3.utils.TvFocusHelper.requestInitialFocus(binding!!.getRoot())
            }
        }

        askNotificationPermission()

        requestStoragePermission =
            registerForActivityResult(RequestMultiplePermissions()) { result ->
                if (result.containsValue(false)) {
                    Toast.makeText(this, "Storage Permission Denied", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Storage Permission Granted", Toast.LENGTH_SHORT).show()
                }
            }

        if (!StoragePermissionHelper.hasAccess(this)) {
            requestStoragePermission()
        }

        UpdateUtil.checkForUpdates(this)
        handleShortcutIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun handleShortcutIntent(launchIntent: Intent?) {
        val action = launchIntent?.action ?: return
        val targetClass: Class<*>? = when (action) {
            "com.harsh.shah.saavnmp3.ACTION_SHORTCUT_SEARCH" -> SearchActivity::class.java
            "com.harsh.shah.saavnmp3.ACTION_SHORTCUT_LIBRARY" -> SavedLibrariesActivity::class.java
            "com.harsh.shah.saavnmp3.ACTION_SHORTCUT_DOWNLOADS" -> DownloadManagerActivity::class.java
            else -> null
        }
        if (targetClass != null) {
            launchIntent.action = Intent.ACTION_MAIN
            startActivity(Intent(this, targetClass))
        }
    }

    // Language selection moved to SearchFragment

    private fun requestStoragePermission() {
        if (!StoragePermissionHelper.hasAccess(this)) {
            requestStoragePermission!!.launch(StoragePermissionHelper.requiredPermissions())
        }
    }

    private fun showSavedLibrariesData() {
        val savedLibraries =
            SharedPreferenceManager.getInstance(this).savedLibrariesData
        val allLists = savedLibraries?.lists?.filterNotNull().orEmpty()
        val hasCustomOrOtherPlaylist = allLists.any { !SharedPreferenceManager.isLikedSongsLibrary(it) }
        if (!hasCustomOrOtherPlaylist) {
            binding!!.savedLibrariesSection.visibility = View.GONE
            binding!!.savedRecyclerView.adapter = null
            return
        }
        val ordered = SharedPreferenceManager.sortLibrariesLikedLast(allLists)
        binding!!.savedLibrariesSection.visibility = View.VISIBLE
        binding!!.savedRecyclerView.setAdapter(
            SavedLibrariesAdapter(ordered, isBoxLayout = true)
        )
    }

    private fun updateHomeGreeting() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greeting = when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
        if (!com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this)) {
            binding?.homeGreeting?.text = greeting
        }
    }

    /**
     * TV support: route remote media keys (play/pause/next/prev/FF/RW) to the
     * player so playback is controllable from the home screen (TV-PP, TV-DP).
     * No drawer focus interception needed anymore — the TV nav row is part of
     * the normal view hierarchy so the framework handles D-pad focus natively.
     */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this) &&
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.handleMediaKeyEvent(
                event, MusicPlayerManager.player
            )
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /**
     * TV-only toolbar buttons — Library and Settings placed after Search so
     * everything is reachable with the D-pad in one row. Downloads and the
     * hamburger drawer are not used on TV.
     */
    private fun setupTvNavigation() {
        binding?.tvLibraryButton?.visibility = View.VISIBLE
        binding?.tvSettingsButton?.visibility = View.VISIBLE

        binding?.tvLibraryButton?.setOnClickListener {
            startActivity(android.content.Intent(this, SavedLibrariesActivity::class.java))
        }
        binding?.tvSettingsButton?.setOnClickListener {
            startActivity(android.content.Intent(this, SettingsActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        NetworkChangeReceiver.registerReceiver(this, networkChangeReceiver)
        showSavedLibrariesData()
        showRecommendedData()
        MiniPlayerHelper.onActivityResume(this)

        val serverRevision = ServerConfig.revision(this)
        val previousRevision = lastServerConfigRevision
        if (previousRevision != null && previousRevision != serverRevision) {
            lastServerConfigRevision = serverRevision
            showShimmerData()
            showData()
        } else if (previousRevision == null) {
            lastServerConfigRevision = serverRevision
        }

        val config = ThemeManager.getThemeConfig(this)
        if (currentThemeConfig != null && currentThemeConfig != config) {
            currentThemeConfig = config
            recreate()
        }
        BottomNavHelper.syncSelection(this, currentTab)
        updateHomeGreeting()
    }

    override fun onPause() {
        super.onPause()
        NetworkChangeReceiver.unregisterReceiver(this, networkChangeReceiver)
        MiniPlayerHelper.onActivityPause(this)
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    private fun showData() {
        songs.clear()
        artists.clear()
        albums.clear()
        playlists.clear()
        trendingSongs.clear()
        charts.clear()
        showRecommendedData()
        showTrendingData()
        showChartsData()

        val selectedLang = SharedPreferenceManager.getInstance(this).homeLanguageFilter
        val songSeeds: List<String>
        val artistSeeds: List<String>
        val albumSeeds: List<String>
        val playlistSeeds: List<String>

        if (selectedLang.equals("All", ignoreCase = true)) {
            songSeeds = listOf("2025","2026","Hits", "Latest", "Romantic", "Chill", "Lo-Fi", "Dance", "Hindi", "Sad", "Love", "Workout", " ")
            artistSeeds = listOf(" ")
            albumSeeds = listOf("2025","2026","Hits", "Latest", "New", "Sad", "Lo-Fi", "Romantic", "Rock", "Pop", "Classic", "Party", " ")
            playlistSeeds = listOf("2025","2026","Hits", "Latest", "Trending", "Party", "Devotional", "Chill", "Love", "Sad", "Top", "Classic", " ")
        } else {
            songSeeds = listOf("$selectedLang Hits", "$selectedLang 2026", "$selectedLang Latest", "$selectedLang Romantic", "$selectedLang Top", selectedLang)
            artistSeeds = listOf(selectedLang)
            albumSeeds = listOf("$selectedLang Hits", "$selectedLang 2026", "$selectedLang Latest", selectedLang)
            playlistSeeds = listOf("$selectedLang Hits", "Best of $selectedLang", "$selectedLang Top 50", selectedLang)
        }
        
        val songQuery = songSeeds.random()
        val artistQuery = artistSeeds.random()
        val albumQuery = albumSeeds.random()
        val playlistQuery = playlistSeeds.random()

        val apiManager = ApiManager(this)

        apiManager.searchSongs(songQuery, 0, 15, object : RequestNetwork.RequestListener {
            override fun onResponse(
                tag: String?,
                response: String?,
                responseHeaders: HashMap<String?, Any?>?
            ) {
                val songSearch = Gson().fromJson(response, SongSearch::class.java)
                Log.i(TAG, "onResponse: $response")
                if (songSearch.success) {
                    val allowExplicit = com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager(this@MainActivity).explicit
                    val resultsList = (songSearch.data?.results ?: emptyList())
                        .filterNotNull()
                        .filter { allowExplicit || !it.explicitContent }
                    for (results in resultsList) {
                        if (results == null) continue
                        val imageList = results.image
                        val imageUrl =
                            if (!imageList.isNullOrEmpty()) imageList[imageList.size - 1]?.url
                                ?: "" else ""
                        songs.add(
                            AlbumItem(
                                results.name(), results.language + " " + results.year,
                                imageUrl, results.id
                            )
                        )
                    }
                    val adapter = ActivityMainPopularSongs(songs)
                    binding!!.popularSongsRecyclerView.setAdapter(adapter)
                    adapter.notifyDataSetChanged()
                    BaseApplicationClass.sharedPreferenceManager?.homeSongsRecommended = songSearch
                } else {
                    try {
                        showOfflineData()
                        Toast.makeText(
                            this@MainActivity, JSONObject(response.toString()).getString("message"),
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (e: JSONException) {
                        Log.e(TAG, "onResponse: ", e)
                    }
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                showOfflineData()
            }
        })

        apiManager.searchArtists(artistQuery, 0, 15, object : RequestNetwork.RequestListener {
            override fun onResponse(
                tag: String?,
                response: String?,
                responseHeaders: HashMap<String?, Any?>?
            ) {
                val artistSearch =
                    Gson().fromJson(response, ArtistsSearch::class.java)
                Log.i(TAG, "onResponse: $response")
                if (artistSearch.success) {
                    val resultsList = artistSearch.data?.results ?: emptyList()
                    for (results in resultsList) {
                        artists.add(results)
                    }
                    val adapter = ActivityMainArtistsItemAdapter(artists)
                    binding!!.popularArtistsRecyclerView.setAdapter(adapter)
                    adapter.notifyDataSetChanged()
                    BaseApplicationClass.sharedPreferenceManager?.homeArtistsRecommended =
                        artistSearch
                } else {
                    try {
                        showOfflineData()
                        Toast.makeText(
                            this@MainActivity, JSONObject(response.toString()).getString("message"),
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (e: JSONException) {
                        Log.e(TAG, "onResponse: ", e)
                    }
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                showOfflineData()
            }
        })

        apiManager.searchAlbums(albumQuery, 0, 15, object : RequestNetwork.RequestListener {
            override fun onResponse(
                tag: String?,
                response: String?,
                responseHeaders: HashMap<String?, Any?>?
            ) {
                val albumsSearch = Gson().fromJson(response, AlbumsSearch::class.java)
                Log.i(TAG, "onResponse: $response")
                if (albumsSearch.success) {
                    val resultsList = albumsSearch.data?.results ?: emptyList()
                    for (results in resultsList) {
                        if (results == null) continue
                        val imageList = results.image
                        val imageUrl =
                            if (!imageList.isNullOrEmpty()) imageList[imageList.size - 1]?.url
                                ?: "" else ""
                        albums.add(
                            AlbumItem(
                                results.name(), results.language + " " + results.year,
                                imageUrl, results.id
                            )
                        )
                    }
                    val adapter = ActivityMainAlbumItemAdapter(albums)
                    binding!!.popularAlbumsRecyclerView.setAdapter(adapter)
                    adapter.notifyDataSetChanged()
                    BaseApplicationClass.sharedPreferenceManager?.homeAlbumsRecommended =
                        albumsSearch
                } else {
                    try {
                        Toast.makeText(
                            this@MainActivity, JSONObject(response.toString()).getString("message"),
                            Toast.LENGTH_SHORT
                        ).show()
                        showOfflineData()
                    } catch (e: JSONException) {
                        Log.e(TAG, "onResponse: ", e)
                    }
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                showOfflineData()
            }
        })

        apiManager.searchPlaylists(
            playlistQuery, null, null,
            object : RequestNetwork.RequestListener {
                override fun onResponse(
                    tag: String?,
                    response: String?,
                    responseHeaders: HashMap<String?, Any?>?
                ) {
                    val playlistsSearch =
                        Gson().fromJson(response, PlaylistsSearch::class.java)
                    Log.i(TAG, "onResponse: $response")
                    if (playlistsSearch.success) {
                        val resultsList = playlistsSearch.data?.results ?: emptyList()
                        for (results in resultsList) {
                            if (results == null) continue
                            val imageList = results.image
                            val imageUrl =
                                if (!imageList.isNullOrEmpty()) imageList[imageList.size - 1]?.url
                                    ?: "" else ""
                            playlists.add(
                                AlbumItem(
                                    results.name(), "",
                                    imageUrl, results.id
                                )
                            )
                        }
                        val adapter = ActivityMainPlaylistAdapter(playlists)
                        binding!!.playlistRecyclerView.setAdapter(adapter)
                        adapter.notifyDataSetChanged()
                        BaseApplicationClass.sharedPreferenceManager?.homePlaylistRecommended =
                            playlistsSearch
                    } else {
                        try {
                            Toast.makeText(
                                this@MainActivity,
                                JSONObject(response.toString()).getString("message"),
                                Toast.LENGTH_SHORT
                            ).show()
                            showOfflineData()
                        } catch (e: JSONException) {
                            Log.e(TAG, "onResponse: ", e)
                        }
                    }
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    showOfflineData()
                }
            })
    }

    private fun currentApiLanguage(): String {
        val selected = SharedPreferenceManager.getInstance(this).homeLanguageFilter
        return if (selected.equals("All", ignoreCase = true)) "hindi" else selected.lowercase()
    }

    private fun showTrendingData() {
        ApiManager(this).retrieveTrending(
            "song",
            currentApiLanguage(),
            object : RequestNetwork.RequestListener {
                override fun onResponse(
                    tag: String?,
                    response: String?,
                    responseHeaders: HashMap<String?, Any?>?
                ) {
                    val trending = runCatching {
                        Gson().fromJson(response, TrendingSongsResponse::class.java)
                    }.getOrNull()
                    if (trending?.success == true) {
                        BaseApplicationClass.sharedPreferenceManager?.homeTrendingSongs = trending
                        renderTrending(trending)
                    } else {
                        showOfflineTrendingData()
                    }
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    showOfflineTrendingData()
                }
            })
    }

    private fun renderTrending(trending: TrendingSongsResponse?) {
        if (isFinishing || isDestroyed) return
        val allowExplicit = SettingsActivity.SettingsSharedPrefManager(this).explicit
        val results = trending?.data
            ?.filterNotNull()
            ?.filter { allowExplicit || !it.explicitContent }
            ?: emptyList()

        trendingSongs.clear()
        results.forEach { song ->
            val imageUrl = song.image?.lastOrNull()?.url ?: ""
            trendingSongs.add(
                AlbumItem(
                    song.name(),
                    "${song.language ?: ""} ${song.year ?: ""}".trim(),
                    imageUrl,
                    song.id
                )
            )
        }

        if (trendingSongs.isEmpty()) {
            binding?.trendingSection?.visibility = View.GONE
            return
        }
        binding?.trendingRecyclerView?.adapter = ActivityMainPopularSongs(trendingSongs)
        binding?.trendingSection?.visibility = View.VISIBLE
    }

    private fun showOfflineTrendingData() {
        renderTrending(BaseApplicationClass.sharedPreferenceManager?.homeTrendingSongs)
    }

    private fun showChartsData() {
        ApiManager(this).retrieveCharts(object : RequestNetwork.RequestListener {
            override fun onResponse(
                tag: String?,
                response: String?,
                responseHeaders: HashMap<String?, Any?>?
            ) {
                val chartsResponse = runCatching {
                    Gson().fromJson(response, ChartsResponse::class.java)
                }.getOrNull()
                if (chartsResponse?.success == true) {
                    BaseApplicationClass.sharedPreferenceManager?.homeCharts = chartsResponse
                    renderCharts(chartsResponse)
                } else {
                    showOfflineChartsData()
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                showOfflineChartsData()
            }
        })
    }

    private fun renderCharts(chartsResponse: ChartsResponse?) {
        if (isFinishing || isDestroyed) return
        val results = chartsResponse?.data?.filterNotNull() ?: emptyList()

        charts.clear()
        results.forEach { chart ->
            val imageUrl = chart.image?.lastOrNull()?.url ?: ""
            val language = chart.language
            val subtitle = buildString {
                append(chart.songCount ?: 0)
                append(" songs")
                if (!language.isNullOrBlank()) {
                    append(" • ")
                    append(language)
                }
            }
            charts.add(AlbumItem(chart.name(), subtitle, imageUrl, chart.id))
        }

        if (charts.isEmpty()) {
            binding?.topChartsSection?.visibility = View.GONE
            return
        }
        binding?.chartsRecyclerView?.adapter = ActivityMainChartAdapter(charts)
        binding?.topChartsSection?.visibility = View.VISIBLE
    }

    private fun showOfflineChartsData() {
        renderCharts(BaseApplicationClass.sharedPreferenceManager?.homeCharts)
    }

    private fun showShimmerData() {
        val dataShimmer: MutableList<AlbumItem?> = ArrayList()
        val artistsShimmer: MutableList<ArtistsSearch.Data.Results?> =
            ArrayList()
        for (i in 0..10) {
            dataShimmer.add(AlbumItem("<shimmer>", "<shimmer>", "<shimmer>", "<shimmer>"))
            artistsShimmer.add(
                ArtistsSearch.Data.Results(
                    "<shimmer>",
                    "<shimmer>",
                    "<shimmer>",
                    "<shimmer>",
                    "<shimmer>",
                    null
                )
            )
        }
        binding!!.recommendedRecyclerView.setAdapter(ActivityMainAlbumItemAdapter(dataShimmer))
        binding!!.trendingRecyclerView.setAdapter(ActivityMainPopularSongs(dataShimmer))
        binding!!.chartsRecyclerView.setAdapter(ActivityMainChartAdapter(dataShimmer))
        binding!!.trendingSection.visibility = View.VISIBLE
        binding!!.topChartsSection.visibility = View.VISIBLE
        binding!!.popularSongsRecyclerView.setAdapter(ActivityMainAlbumItemAdapter(dataShimmer))
        binding!!.popularAlbumsRecyclerView.setAdapter(ActivityMainAlbumItemAdapter(dataShimmer))
        binding!!.popularArtistsRecyclerView.setAdapter(
            ActivityMainArtistsItemAdapter(
                artistsShimmer
            )
        )
        binding!!.playlistRecyclerView.setAdapter(ActivityMainPlaylistAdapter(dataShimmer))
    }

    private fun showRecommendedData() {
        com.harsh.shah.saavnmp3.utils.RecommendationManager.getHomePersonalizedRecommendations(this) { title, subtitle, items ->
            if (isFinishing || isDestroyed) return@getHomePersonalizedRecommendations
            if (items.isNotEmpty()) {
                binding?.recommendedForYouSection?.visibility = View.VISIBLE
                binding?.recommendedSectionTitle?.text = title
                binding?.recommendedSectionSubtitle?.text = subtitle
                binding?.recommendedRecyclerView?.adapter = ActivityMainPopularSongs(items.toMutableList())
            } else {
                binding?.recommendedForYouSection?.visibility = View.GONE
            }
        }
    }

    private fun showOfflineData() {
        val prefManager = BaseApplicationClass.sharedPreferenceManager ?: return
        songs.clear()
        artists.clear()
        albums.clear()
        playlists.clear()
        showOfflineTrendingData()
        showOfflineChartsData()

        val songSearch: SongSearch? = prefManager.homeSongsRecommended
        if (songSearch != null) {
            val resultsList = songSearch.data?.results ?: emptyList()
            for (results in resultsList) {
                if (results == null) continue
                val imageList = results.image
                val imageUrl =
                    if (!imageList.isNullOrEmpty()) imageList[imageList.size - 1]?.url ?: "" else ""
                songs.add(
                    AlbumItem(
                        results.name(), results.language + " " + results.year,
                        imageUrl, results.id
                    )
                )
            }
            val adapter = ActivityMainPopularSongs(songs)
            binding!!.popularSongsRecyclerView.setAdapter(adapter)
            adapter.notifyDataSetChanged()
        }

        val artistsSearch: ArtistsSearch? = prefManager.homeArtistsRecommended
        if (artistsSearch != null) {
            val resultsList = artistsSearch.data?.results ?: emptyList()
            for (results in resultsList) {
                artists.add(results)
            }
            val adapter = ActivityMainArtistsItemAdapter(artists)
            binding!!.popularArtistsRecyclerView.setAdapter(adapter)
            adapter.notifyDataSetChanged()
        }

        val albumsSearch: AlbumsSearch? = prefManager.homeAlbumsRecommended
        if (albumsSearch != null) {
            val resultsList = albumsSearch.data?.results ?: emptyList()
            for (results in resultsList) {
                if (results == null) continue
                val imageList = results.image
                val imageUrl =
                    if (!imageList.isNullOrEmpty()) imageList[imageList.size - 1]?.url ?: "" else ""
                albums.add(
                    AlbumItem(
                        results.name(), results.language + " " + results.year,
                        imageUrl, results.id
                    )
                )
            }
            val adapter = ActivityMainAlbumItemAdapter(albums)
            binding!!.popularAlbumsRecyclerView.setAdapter(adapter)
            adapter.notifyDataSetChanged()
        }

        val playlistsSearch: PlaylistsSearch? = prefManager.homePlaylistRecommended
        if (playlistsSearch != null) {
            val resultsList = playlistsSearch.data?.results ?: emptyList()
            for (results in resultsList) {
                if (results == null) continue
                val imageList = results.image
                val imageUrl =
                    if (!imageList.isNullOrEmpty()) imageList[imageList.size - 1]?.url ?: "" else ""
                playlists.add(
                    AlbumItem(
                        results.name(), "", imageUrl,
                        results.id
                    )
                )
            }
            val adapter = ActivityMainPlaylistAdapter(playlists)
            binding!!.playlistRecyclerView.setAdapter(adapter)
            adapter.notifyDataSetChanged()
        }
    }

    private fun switchToTab(tab: BottomNavHelper.Tab) {
        currentTab = tab
        BottomNavHelper.syncSelection(this, tab)
        val container = findViewById<View>(R.id.tab_fragment_container) ?: return
        val toolbar = findViewById<View>(R.id.toolbar)
        val refresh = binding?.refreshLayout
        if (tab == BottomNavHelper.Tab.HOME) {
            container.visibility = View.GONE
            toolbar?.visibility = View.VISIBLE
            refresh?.visibility = View.VISIBLE
            return
        }
        toolbar?.visibility = View.GONE
        refresh?.visibility = View.GONE
        container.visibility = View.VISIBLE

        val tag = when (tab) {
            BottomNavHelper.Tab.LIBRARY -> "tab_library"
            BottomNavHelper.Tab.SEARCH -> "tab_search"
            BottomNavHelper.Tab.SETTINGS -> "tab_settings"
            BottomNavHelper.Tab.HOME -> return
        }
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()
        for (existingTag in listOf("tab_library", "tab_search", "tab_settings")) {
            val f = fm.findFragmentByTag(existingTag)
            if (f != null && existingTag != tag) {
                tx.hide(f)
            }
        }
        var target = fm.findFragmentByTag(tag)
        if (target == null) {
            target = when (tab) {
                BottomNavHelper.Tab.LIBRARY -> com.harsh.shah.saavnmp3.fragments.LibraryFragment()
                BottomNavHelper.Tab.SEARCH -> com.harsh.shah.saavnmp3.fragments.SearchFragment()
                BottomNavHelper.Tab.SETTINGS -> com.harsh.shah.saavnmp3.fragments.SettingsFragment()
                BottomNavHelper.Tab.HOME -> return
            }
            tx.add(R.id.tab_fragment_container, target, tag)
        } else {
            tx.show(target)
        }
        tx.commitAllowingStateLoss()
    }

    fun openSearch(view: View?) {
        if (!com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this)) {
            switchToTab(BottomNavHelper.Tab.SEARCH)
        } else {
            startActivity(Intent(this, SearchActivity::class.java))
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(RequestPermission()) { _: Boolean? -> }

    private fun askNotificationPermission() {
        // This is only necessary for API level >= 33 (TIRAMISU)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                // Directly ask for the permission
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    companion object {
        fun calculateNoOfColumns(
            context: Context,
            columnWidthDp: Float
        ): Int { // For example columnWidthDp=180
            val displayMetrics = context.resources.displayMetrics
            val screenWidthDp = displayMetrics.widthPixels / displayMetrics.density
            return (screenWidthDp / columnWidthDp + 0.5).toInt() // +0.5 for correct rounding to int.
        }
    }
}
