package com.harsh.shah.saavnmp3.activities

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.adapters.ActivitySearchListItemAdapter
import com.harsh.shah.saavnmp3.databinding.ActivitySearchBinding
import com.harsh.shah.saavnmp3.model.SearchListItem
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.GlobalSearch
import com.harsh.shah.saavnmp3.records.GlobalSearch.Data.TopQuery
import com.harsh.shah.saavnmp3.records.AlbumsSearch
import com.harsh.shah.saavnmp3.records.SongSearch
import com.harsh.shah.saavnmp3.records.PlaylistsSearch
import com.harsh.shah.saavnmp3.records.ArtistsSearch
import com.harsh.shah.saavnmp3.utils.MiniPlayerHelper
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.attachSnapHelper
import me.everything.android.ui.overscroll.OverScrollDecoratorHelper
import java.util.Locale
import androidx.core.net.toUri
import com.harsh.shah.saavnmp3.utils.ThemeManager

class SearchActivity : AppCompatActivity() {
    var binding: ActivitySearchBinding? = null
    private val TAG = "SearchActivity"
    var globalSearch: GlobalSearch? = null
    private val searchHandler = Handler(Looper.getMainLooper())
    private var searchRunnable: Runnable? = null
    private var currentQuery: String = ""

    // ── Search history ────────────────────────────────────────────────────────
    private val HISTORY_PREFS = "search_history"
    private val HISTORY_KEY   = "queries"
    private val MAX_HISTORY   = 8

    private fun loadHistory(): ArrayDeque<String> {
        val prefs = getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        val set   = prefs.getStringSet(HISTORY_KEY, emptySet()) ?: emptySet()
        // The set is unordered – we store order as "0:query" prefixes
        return set
            .mapNotNull { entry ->
                val idx = entry.indexOf(':')
                if (idx < 0) null else Pair(entry.substring(0, idx).toIntOrNull() ?: 0, entry.substring(idx + 1))
            }
            .sortedByDescending { it.first }
            .map { it.second }
            .let { ArrayDeque(it) }
    }

    private fun saveHistory(history: ArrayDeque<String>) {
        val prefs = getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        val set = history.mapIndexed { idx, q -> "${history.size - idx}:$q" }.toSet()
        prefs.edit().putStringSet(HISTORY_KEY, set).apply()
    }

    private fun addToHistory(query: String) {
        if (query.isBlank()) return
        val history = loadHistory()
        history.remove(query)          // de-dupe
        history.addFirst(query)        // most recent first
        while (history.size > MAX_HISTORY) history.removeLast()
        saveHistory(history)
    }

    private fun clearHistory() {
        saveHistory(ArrayDeque())
    }

    /** Rebuild history chips from SharedPreferences */
    private fun refreshHistoryPanel() {
        val history = loadHistory()
        val chipGroup = binding!!.historyChipGroup
        val container = binding!!.searchHistoryContainer
        chipGroup.removeAllViews()
        if (history.isEmpty()) {
            container.visibility = View.GONE
            return
        }
        history.forEach { query ->
            val chip = Chip(this)
            chip.text = query
            chip.isCheckable = false
            chip.setOnClickListener {
                binding!!.edittext.setText(query)
                binding!!.edittext.setSelection(query.length)
                hideHistoryPanel()
                showData(query)
            }
            chipGroup.addView(chip)
        }
        // Only show if the edit field is currently empty and focused
        val isEmpty = binding!!.edittext.text.isNullOrEmpty()
        container.visibility = if (isEmpty) View.VISIBLE else View.GONE
    }

    private fun showHistoryPanel() {
        refreshHistoryPanel()
    }

    private fun hideHistoryPanel() {
        binding!!.searchHistoryContainer.visibility = View.GONE
    }
    // ─────────────────────────────────────────────────────────────────────────

    private var searchPage = 0
    private var isSearchLoading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivitySearchBinding.inflate(layoutInflater)
        setContentView(binding!!.getRoot())
        MiniPlayerHelper.initMiniPlayer(this)
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.setup(
            this,
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.Tab.SEARCH
        ) {
            binding?.edittext?.requestFocus()
        }
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(this)
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.registerTabBackToHome(this)
        com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvOverscanIfNeeded(binding!!.getRoot())

        OverScrollDecoratorHelper.setUpOverScroll(binding!!.hscrollview)
        val widthDp = resources.configuration.screenWidthDp
        val spanCount = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || widthDp >= 600) {
            maxOf(2, if (widthDp > 0) widthDp / 320 else 2)
        } else {
            1
        }
        binding!!.recyclerView.setLayoutManager(GridLayoutManager(this, spanCount))
        setupBrowseCategories(widthDp)
        binding!!.recyclerView.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                if (dy > 0 && !isSearchLoading && currentQuery.isNotBlank()) {
                    val layoutManager = recyclerView.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager
                    val totalItemCount = layoutManager?.itemCount ?: 0
                    val lastVisibleItem = layoutManager?.findLastVisibleItemPosition() ?: 0
                    if (totalItemCount <= lastVisibleItem + 4) {
                        loadMoreResults()
                    }
                }
            }
        })

        // Show history when field is focused and empty
        binding!!.edittext.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus && binding!!.edittext.text.isNullOrEmpty()) {
                showHistoryPanel()
            } else if (!hasFocus) {
                hideHistoryPanel()
            }
        }

        // Clear all history
        binding!!.clearHistoryBtn.setOnClickListener {
            clearHistory()
            hideHistoryPanel()
        }

        binding!!.chipGroup.setOnCheckedStateChangeListener { _: ChipGroup?, checkedIds: MutableList<Int?>? ->
            Log.i("SearchActivity", "checkedIds: $checkedIds")
            if (globalSearch != null) {
                if (globalSearch!!.success) {
                    refreshData()
                }
            }
        }

        binding!!.edittext.setOnEditorActionListener { textView: TextView?, _: Int, _: KeyEvent? ->
            val q = textView!!.text.toString()
            addToHistory(q)
            showData(q)
            Log.i(TAG, "onCreate: $q")
            binding!!.edittext.clearFocus()
            hideKeyboard(binding!!.edittext)
            true
        }

        // Show/hide clear icon and history panel based on text input
        binding!!.edittext.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable) {
                if (s.toString().isEmpty()) {
                    binding!!.clearIcon.visibility = View.GONE
                    binding!!.browseCategoriesSection?.visibility = View.VISIBLE
                    binding!!.recyclerView.visibility = View.GONE
                    if (binding!!.edittext.hasFocus()) showHistoryPanel() else hideHistoryPanel()
                } else {
                    binding!!.clearIcon.visibility = View.VISIBLE
                    binding!!.browseCategoriesSection?.visibility = View.GONE
                    binding!!.recyclerView.visibility = View.VISIBLE
                    hideHistoryPanel()
                }

                searchRunnable?.let { searchHandler.removeCallbacks(it) }
                searchRunnable = Runnable {
                    val query = s.toString().trim()
                    if (query.isNotEmpty()) {
                        showData(query)
                    } else {
                        currentQuery = ""
                        binding!!.recyclerView.adapter = ActivitySearchListItemAdapter(mutableListOf())
                    }
                }
                searchHandler.postDelayed(searchRunnable!!, 500)
            }

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        // Clear input when clear icon is clicked
        binding!!.clearIcon.setOnClickListener {
            binding!!.edittext.setText("")
        }
    }

    private data class BrowseCategory(
        val title: String,
        val subtitle: String,
        val query: String,
        val colorHex: Int,
        val iconRes: Int
    )

    private fun setupBrowseCategories(widthDp: Int) {
        val categories = listOf(
            BrowseCategory("Trending Hits", "Mood & Genre", "trending top hits", 0xFF8C2D4A.toInt(), R.drawable.bolt_24px),
            BrowseCategory("Hindi", "Language", "top hindi songs", 0xFF1E4D6B.toInt(), R.drawable.baseline_library_music_24),
            BrowseCategory("English", "Language", "top english songs", 0xFF3E2D6B.toInt(), R.drawable.baseline_album_24),
            BrowseCategory("Punjabi", "Language", "top punjabi songs", 0xFF6B3E1E.toInt(), R.drawable.baseline_library_music_24),
            BrowseCategory("Tamil", "Language", "top tamil songs", 0xFF1B5442.toInt(), R.drawable.baseline_album_24),
            BrowseCategory("Telugu", "Language", "top telugu songs", 0xFF5E2B3E.toInt(), R.drawable.baseline_library_music_24),
            BrowseCategory("Lo-Fi & Chill", "Mood & Genre", "lofi chill", 0xFF284B52.toInt(), R.drawable.ic_sleep_timer),
            BrowseCategory("Workout", "Mood & Genre", "workout gym hits", 0xFF6E2626.toInt(), R.drawable.ic_speed),
            BrowseCategory("Party", "Mood & Genre", "party dance hits", 0xFF4F2B63.toInt(), R.drawable.shuffle_24px),
            BrowseCategory("Romantic", "Mood & Genre", "romantic love songs", 0xFF7A2848.toInt(), R.drawable.favorite_24px),
            BrowseCategory("Malayalam", "Language", "top malayalam songs", 0xFF244D36.toInt(), R.drawable.baseline_library_music_24),
            BrowseCategory("Kannada", "Language", "top kannada songs", 0xFF4A3D1B.toInt(), R.drawable.baseline_album_24),
            BrowseCategory("Bengali", "Language", "top bengali songs", 0xFF2E3F5E.toInt(), R.drawable.baseline_library_music_24),
            BrowseCategory("Marathi", "Language", "top marathi songs", 0xFF5E3920.toInt(), R.drawable.baseline_album_24),
            BrowseCategory("Gujarati", "Language", "top gujarati songs", 0xFF244E59.toInt(), R.drawable.baseline_library_music_24),
            BrowseCategory("Bhojpuri", "Language", "top bhojpuri songs", 0xFF54304D.toInt(), R.drawable.baseline_album_24),
            BrowseCategory("90s Retro", "Mood & Genre", "90s retro hits", 0xFF3E4554.toInt(), R.drawable.ic_history),
            BrowseCategory("Devotional", "Mood & Genre", "bhakti devotional", 0xFF66491D.toInt(), R.drawable.star_24px)
        )
        val cols = if (widthDp >= 600) 3 else 2
        binding!!.browseCategoriesRecycler?.layoutManager = GridLayoutManager(this, cols)
        binding!!.browseCategoriesRecycler?.adapter = object : androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): androidx.recyclerview.widget.RecyclerView.ViewHolder {
                val v = android.view.LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_search_browse_card, parent, false)
                return object : androidx.recyclerview.widget.RecyclerView.ViewHolder(v) {}
            }

            override fun getItemCount(): Int = categories.size

            override fun onBindViewHolder(holder: androidx.recyclerview.widget.RecyclerView.ViewHolder, position: Int) {
                val cat = categories[position]
                val card = holder.itemView.findViewById<com.google.android.material.card.MaterialCardView>(R.id.card)
                val title = holder.itemView.findViewById<TextView>(R.id.title)
                val subtitle = holder.itemView.findViewById<TextView>(R.id.subtitle)
                val icon = holder.itemView.findViewById<android.widget.ImageView>(R.id.badge_icon)
                card.setCardBackgroundColor(cat.colorHex)
                title.text = cat.title
                subtitle.text = cat.subtitle
                icon.setImageResource(cat.iconRes)
                com.harsh.shah.saavnmp3.utils.MotionHelper.applyPressScale(card, 0.95f)
                card.setOnClickListener {
                    binding!!.edittext.setText(cat.query)
                    binding!!.edittext.setSelection(cat.query.length)
                    binding!!.edittext.clearFocus()
                    hideKeyboard(binding!!.edittext)
                    hideHistoryPanel()
                    binding!!.browseCategoriesSection?.visibility = View.GONE
                    binding!!.recyclerView.visibility = View.VISIBLE
                    addToHistory(cat.query)
                    showData(cat.query)
                }
            }
        }
    }

    private fun hideKeyboard(view: View) {
        val inputMethodManager = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager?
        inputMethodManager?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun loadMoreResults() {
        val query = currentQuery
        if (query.isBlank() || isSearchLoading) return
        val checkedChipId = binding?.chipGroup?.checkedChipId ?: return
        if (checkedChipId == R.id.chip_all) return

        isSearchLoading = true
        searchPage++
        val nextPage = searchPage

        val adapter = binding?.recyclerView?.adapter as? ActivitySearchListItemAdapter ?: run {
            isSearchLoading = false
            return
        }

        when (checkedChipId) {
            R.id.chip_song -> {
                ApiManager(this).searchSongs(query, nextPage, 20, object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        isSearchLoading = false
                        if (query != currentQuery) return
                        val songSearch = Gson().fromJson(response, SongSearch::class.java)
                        val results = songSearch?.data?.results?.filterNotNull() ?: emptyList()
                        val allowExplicit = com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager(this@SearchActivity).explicit
                        val newItems = results.filter { allowExplicit || !it.explicitContent }.map {
                            SearchListItem(it.id, it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url ?: "", SearchListItem.Type.SONG)
                        }
                        if (newItems.isNotEmpty()) {
                            adapter.data.addAll(newItems)
                            adapter.notifyItemRangeInserted(adapter.data.size - newItems.size, newItems.size)
                        }
                    }
                    override fun onErrorResponse(tag: String?, message: String?) {
                        isSearchLoading = false
                    }
                })
            }
            R.id.chip_albums -> {
                ApiManager(this).searchAlbums(query, nextPage, 20, object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        isSearchLoading = false
                        if (query != currentQuery) return
                        val albumSearch = Gson().fromJson(response, AlbumsSearch::class.java)
                        val results = albumSearch?.data?.results?.filterNotNull() ?: emptyList()
                        val newItems = results.map {
                            SearchListItem(it.id, it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url ?: "", SearchListItem.Type.ALBUM)
                        }
                        if (newItems.isNotEmpty()) {
                            adapter.data.addAll(newItems)
                            adapter.notifyItemRangeInserted(adapter.data.size - newItems.size, newItems.size)
                        }
                    }
                    override fun onErrorResponse(tag: String?, message: String?) {
                        isSearchLoading = false
                    }
                })
            }
            R.id.chip_playlists -> {
                ApiManager(this).searchPlaylists(query, nextPage, 20, object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        isSearchLoading = false
                        if (query != currentQuery) return
                        val playlistSearch = Gson().fromJson(response, PlaylistsSearch::class.java)
                        val results = playlistSearch?.data?.results?.filterNotNull() ?: emptyList()
                        val newItems = results.map {
                            SearchListItem(it.id, it.name(), "", it.image?.lastOrNull()?.url ?: "", SearchListItem.Type.PLAYLIST)
                        }
                        if (newItems.isNotEmpty()) {
                            adapter.data.addAll(newItems)
                            adapter.notifyItemRangeInserted(adapter.data.size - newItems.size, newItems.size)
                        }
                    }
                    override fun onErrorResponse(tag: String?, message: String?) {
                        isSearchLoading = false
                    }
                })
            }
            R.id.chip_artists -> {
                ApiManager(this).searchArtists(query, nextPage, 20, object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        isSearchLoading = false
                        if (query != currentQuery) return
                        val artistSearch = Gson().fromJson(response, ArtistsSearch::class.java)
                        val results = artistSearch?.data?.results?.filterNotNull() ?: emptyList()
                        val newItems = results.map {
                            SearchListItem(it.id, it.name(), it.role ?: "Artist", it.image?.lastOrNull()?.url ?: "", SearchListItem.Type.ARTIST)
                        }
                        if (newItems.isNotEmpty()) {
                            adapter.data.addAll(newItems)
                            adapter.notifyItemRangeInserted(adapter.data.size - newItems.size, newItems.size)
                        }
                    }
                    override fun onErrorResponse(tag: String?, message: String?) {
                        isSearchLoading = false
                    }
                })
            }
            else -> {
                isSearchLoading = false
            }
        }
    }

    private fun showData(query: String) {
        searchPage = 0
        addToHistory(query)
        currentQuery = query
        showShimmerData()

        if ((query.startsWith("http") || query.startsWith("www")) && query.contains("jiosaavn.com")) {
            val intent = Intent(Intent.ACTION_VIEW, query.toUri())
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            intent.data = query.toUri()
            startActivity(intent)
            return
        }

        val apiManager = ApiManager(this)
        apiManager.globalSearch(query, object : RequestNetwork.RequestListener {
            val sharedPreferenceManager: SharedPreferenceManager =
                SharedPreferenceManager.getInstance(this@SearchActivity)

            override fun onResponse(
                tag: String?,
                response: String?,
                responseHeaders: HashMap<String?, Any?>?
            ) {
                if (query != currentQuery) return
                globalSearch = Gson().fromJson(response, GlobalSearch::class.java)
                if (globalSearch!!.success) {
                    sharedPreferenceManager.setSearchResultCache(query, globalSearch)
                    refreshData()
                } else {
                    Toast.makeText(
                        this@SearchActivity,
                        "Couldn't load search results. Please try again.",
                        Toast.LENGTH_SHORT
                    ).show()
                    onFailed()
                }
                Log.i(TAG, "onResponse: $response")
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                if (query != currentQuery) return
                Log.e(TAG, "onErrorResponse: $message")
                Toast.makeText(
                    this@SearchActivity,
                    "Couldn't load search results. Please try again.",
                    Toast.LENGTH_SHORT
                ).show()
                onFailed()
            }

            fun onFailed() {
                if (query != currentQuery) return
                val resultOffline = sharedPreferenceManager.getSearchResult(query)
                if (resultOffline != null) {
                    globalSearch = resultOffline
                    refreshData()
                }
            }
        })
    }

    private fun refreshData() {
        val data: MutableList<SearchListItem?> = ArrayList()
        val checkedChipId = binding!!.chipGroup.checkedChipId
        val query = currentQuery
        val allowExplicit = com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager(this).explicit

        if (checkedChipId == R.id.chip_all) {
            globalSearch?.data?.topQuery?.results?.forEach { item: TopQuery.Results? ->
                if (item == null) return@forEach
                if (!(item.type == "song" || item.type == "album" || item.type == "playlist" || item.type == "artist")) return@forEach
                
                val images = item.image
                val imageUrl = if (!images.isNullOrEmpty()) images[images.size - 1]?.url ?: "" else ""
                
                data.add(
                    SearchListItem(
                        item.id,
                        item.title(),
                        item.description(),
                        imageUrl,
                        SearchListItem.Type.valueOf(item.type.uppercase(Locale.getDefault()))
                    )
                )
            }
            addSongsData(data)
            addAlbumsData(data)
            addPlaylistsData(data)
            addArtistsData(data)
            if (!data.isEmpty()) {
                val uniqueData = data.filterNotNull().distinctBy { it.id }.toMutableList()
                binding!!.recyclerView.setAdapter(ActivitySearchListItemAdapter(uniqueData))
            }
        } else if (checkedChipId == R.id.chip_albums) {
            addAlbumsData(data)
            if (!data.isEmpty()) {
                binding!!.recyclerView.setAdapter(ActivitySearchListItemAdapter(data.filterNotNull().toMutableList()))
            }
            if (query.isNotBlank()) {
                ApiManager(this).searchAlbums(query, 0, 40, object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        if (query != currentQuery || binding?.chipGroup?.checkedChipId != R.id.chip_albums) return
                        val albumSearch = Gson().fromJson(response, AlbumsSearch::class.java)
                        if (albumSearch?.success == true) {
                            val results = albumSearch.data?.results ?: emptyList()
                            val albumItems = results.filterNotNull().map { item ->
                                val img = item.image?.lastOrNull()?.url ?: ""
                                SearchListItem(item.id, item.name(), "${item.language ?: ""} ${item.year ?: ""}".trim(), img, SearchListItem.Type.ALBUM)
                            }
                            if (albumItems.isNotEmpty()) {
                                binding?.recyclerView?.adapter = ActivitySearchListItemAdapter(albumItems.toMutableList())
                            }
                        }
                    }
                    override fun onErrorResponse(tag: String?, message: String?) {}
                })
            }
        } else if (checkedChipId == R.id.chip_song) {
            addSongsData(data)
            if (!data.isEmpty()) {
                binding!!.recyclerView.setAdapter(ActivitySearchListItemAdapter(data.filterNotNull().toMutableList()))
            }
            if (query.isNotBlank()) {
                ApiManager(this).searchSongs(query, 0, 40, object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        if (query != currentQuery || binding?.chipGroup?.checkedChipId != R.id.chip_song) return
                        val songSearch = Gson().fromJson(response, SongSearch::class.java)
                        if (songSearch?.success == true) {
                            val results = songSearch.data?.results ?: emptyList()
                            val allowExplicitSong = com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager(this@SearchActivity).explicit
                            val songItems = results.filterNotNull()
                                .filter { allowExplicitSong || !it.explicitContent }
                                .map { item ->
                                val img = item.image?.lastOrNull()?.url ?: ""
                                SearchListItem(item.id, item.name(), "${item.language ?: ""} ${item.year ?: ""}".trim(), img, SearchListItem.Type.SONG)
                            }
                            if (songItems.isNotEmpty()) {
                                binding?.recyclerView?.adapter = ActivitySearchListItemAdapter(songItems.toMutableList())
                            }
                        }
                    }
                    override fun onErrorResponse(tag: String?, message: String?) {}
                })
            }
        } else if (checkedChipId == R.id.chip_playlists) {
            addPlaylistsData(data)
            if (!data.isEmpty()) {
                binding!!.recyclerView.setAdapter(ActivitySearchListItemAdapter(data.filterNotNull().toMutableList()))
            }
            if (query.isNotBlank()) {
                ApiManager(this).searchPlaylists(query, 0, 40, object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        if (query != currentQuery || binding?.chipGroup?.checkedChipId != R.id.chip_playlists) return
                        val playlistSearch = Gson().fromJson(response, PlaylistsSearch::class.java)
                        if (playlistSearch?.success == true) {
                            val results = playlistSearch.data?.results ?: emptyList()
                            val playlistItems = results.filterNotNull().map { item ->
                                val img = item.image?.lastOrNull()?.url ?: ""
                                SearchListItem(item.id, item.name(), "", img, SearchListItem.Type.PLAYLIST)
                            }
                            if (playlistItems.isNotEmpty()) {
                                binding?.recyclerView?.adapter = ActivitySearchListItemAdapter(playlistItems.toMutableList())
                            }
                        }
                    }
                    override fun onErrorResponse(tag: String?, message: String?) {}
                })
            }
        } else if (checkedChipId == R.id.chip_artists) {
            addArtistsData(data)
            if (!data.isEmpty()) {
                binding!!.recyclerView.setAdapter(ActivitySearchListItemAdapter(data.filterNotNull().toMutableList()))
            }
            if (query.isNotBlank()) {
                ApiManager(this).searchArtists(query, 0, 40, object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        if (query != currentQuery || binding?.chipGroup?.checkedChipId != R.id.chip_artists) return
                        val artistSearch = Gson().fromJson(response, ArtistsSearch::class.java)
                        if (artistSearch?.success == true) {
                            val results = artistSearch.data?.results ?: emptyList()
                            val artistItems = results.filterNotNull().map { item ->
                                val img = item.image?.lastOrNull()?.url ?: ""
                                SearchListItem(item.id, item.name(), item.role ?: "Artist", img, SearchListItem.Type.ARTIST)
                            }
                            if (artistItems.isNotEmpty()) {
                                binding?.recyclerView?.adapter = ActivitySearchListItemAdapter(artistItems.toMutableList())
                            }
                        }
                    }
                    override fun onErrorResponse(tag: String?, message: String?) {}
                })
            }
        } else {
            throw IllegalStateException("Unexpected value: " + binding!!.chipGroup.checkedChipId)
        }
    }

    private fun addSongsData(data: MutableList<SearchListItem?>) {
        val allowExplicit = com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager(this).explicit
        globalSearch!!.data?.songs?.results?.forEach { item: GlobalSearch.Data.Songs.Results? ->
                if (item == null) return@forEach
                if (!allowExplicit && item.description().contains("(Explicit)", ignoreCase = true)) return@forEach
                val images = item.image
                val imageUrl = if (!images.isNullOrEmpty()) images[images.size - 1]?.url ?: "" else ""
            data.add(
                SearchListItem(
                    item.id,
                    item.title(),
                    item.description(),
                    imageUrl,
                    SearchListItem.Type.SONG
                )
            )
        }
    }

    private fun addAlbumsData(data: MutableList<SearchListItem?>) {
        globalSearch!!.data?.albums?.results?.forEach { item: GlobalSearch.Data.Albums.Results? ->
            if (item == null) return@forEach
            val images = item.image
            val imageUrl = if (!images.isNullOrEmpty()) images[images.size - 1]?.url ?: "" else ""
            data.add(
                SearchListItem(
                    item.id,
                    item.title(),
                    item.description(),
                    imageUrl,
                    SearchListItem.Type.ALBUM
                )
            )
        }
    }

    private fun addPlaylistsData(data: MutableList<SearchListItem?>) {
        globalSearch!!.data?.playlists?.results?.forEach { item: GlobalSearch.Data.Playlists.Results? ->
            if (item == null) return@forEach
            val images = item.image
            val imageUrl = if (!images.isNullOrEmpty()) images[images.size - 1]?.url ?: "" else ""
            data.add(
                SearchListItem(
                    item.id,
                    item.title(),
                    item.description(),
                    imageUrl,
                    SearchListItem.Type.PLAYLIST
                )
            )
        }
    }

    private fun addArtistsData(data: MutableList<SearchListItem?>) {
        globalSearch!!.data?.artists?.results?.forEach { item: GlobalSearch.Data.Artists.Results? ->
            if (item == null) return@forEach
            val images = item.image
            val imageUrl = if (!images.isNullOrEmpty()) images[images.size - 1]?.url ?: "" else ""
            data.add(
                SearchListItem(
                    item.id,
                    item.title(),
                    item.description(),
                    imageUrl,
                    SearchListItem.Type.ARTIST
                )
            )
        }
    }

    private fun showShimmerData() {
        val data: MutableList<SearchListItem?> = ArrayList()
        for (i in 0..10) {
            data.add(
                SearchListItem(
                    "<shimmer>",
                    "",
                    "",
                    "",
                    SearchListItem.Type.SONG
                )
            )
        }
        binding!!.recyclerView.setAdapter(ActivitySearchListItemAdapter(data.filterNotNull().toMutableList()))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(this)
    }

    override fun onResume() {
        super.onResume()
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.syncSelection(
            this,
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.Tab.SEARCH
        )
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(this)
        MiniPlayerHelper.onActivityResume(this)
    }

    override fun onPause() {
        super.onPause()
        MiniPlayerHelper.onActivityPause(this)
    }

    fun backPress(view: View?) {
        finish()
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this) &&
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.handleMediaKeyEvent(
                event, com.harsh.shah.saavnmp3.utils.MusicPlayerManager.player
            )
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
