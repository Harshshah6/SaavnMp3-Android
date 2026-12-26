package com.harsh.shah.saavnmp3.fragments

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.harsh.shah.saavnmp3.activities.*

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

class SearchFragment : Fragment() {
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
        val prefs = requireContext().getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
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
        val prefs = requireContext().getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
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
            val chip = Chip(requireContext()).apply {
                text = query
                isCheckable = false
                chipStrokeWidth = 0f
                shapeAppearanceModel = shapeAppearanceModel.toBuilder()
                    .setAllCornerSizes(999f)
                    .build()
                setChipBackgroundColorResource(R.color.surfaceContainerHigh)
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.textMain))
            }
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

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = ActivitySearchBinding.inflate(inflater, container, false)
        return binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val toolbar = binding!!.root.findViewById<View>(R.id.toolbar)
        if (activity is MainActivity) {
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.detachEmbeddedChrome(this, binding!!.root, toolbar)
        } else {
            val host = requireActivity() as androidx.appcompat.app.AppCompatActivity
            com.harsh.shah.saavnmp3.utils.EdgeToEdgeHelper.enableForTabScreen(
                host,
                toolbar,
                binding!!.root.findViewById(R.id.bottom_nav)
            )
            MiniPlayerHelper.initMiniPlayer(host)
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.setup(
                host,
                com.harsh.shah.saavnmp3.utils.BottomNavHelper.Tab.SEARCH
            )
             { binding?.edittext?.requestFocus() }
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(host)
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.registerTabBackToHome(host)
        }
        com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvOverscanIfNeeded(binding!!.getRoot())

        OverScrollDecoratorHelper.setUpOverScroll(binding!!.hscrollview)
        setupMoodsGrid()
        val widthDp = requireContext().resources.configuration.screenWidthDp
        val spanCount = if (requireContext().resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || widthDp >= 600) {
            maxOf(2, if (widthDp > 0) widthDp / 320 else 2)
        } else {
            1
        }
        binding!!.recyclerView.setLayoutManager(GridLayoutManager(requireContext(), spanCount))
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

        binding!!.edittext.requestFocus()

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
                val empty = s.toString().isEmpty()
                if (empty) {
                    binding!!.clearIcon.visibility = View.GONE
                    binding!!.root.findViewById<View>(R.id.search_moods_section)?.visibility = View.VISIBLE
                    showHistoryPanel()
                } else {
                    binding!!.clearIcon.visibility = View.VISIBLE
                    binding!!.root.findViewById<View>(R.id.search_moods_section)?.visibility = View.GONE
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

        // Show history immediately if the field opens empty
        if (binding!!.edittext.text.isNullOrEmpty()) showHistoryPanel()
    }

    private fun hideKeyboard(view: View) {
        val inputMethodManager = requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as InputMethodManager?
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
                ApiManager(requireActivity()).searchSongs(query, nextPage, 20, object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        isSearchLoading = false
                        if (query != currentQuery) return
                        val songSearch = Gson().fromJson(response, SongSearch::class.java)
                        val results = songSearch?.data?.results?.filterNotNull() ?: emptyList()
                        val allowExplicit = com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager(requireContext()).explicit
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
                ApiManager(requireActivity()).searchAlbums(query, nextPage, 20, object : RequestNetwork.RequestListener {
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
                ApiManager(requireActivity()).searchPlaylists(query, nextPage, 20, object : RequestNetwork.RequestListener {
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
                ApiManager(requireActivity()).searchArtists(query, nextPage, 20, object : RequestNetwork.RequestListener {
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

        val apiManager = ApiManager(requireActivity())
        apiManager.globalSearch(query, object : RequestNetwork.RequestListener {
            val sharedPreferenceManager: SharedPreferenceManager =
                SharedPreferenceManager.getInstance(requireContext())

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
                        requireContext(),
                        "Opps, There was an error while searching",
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
                    requireContext(),
                    "Opps, There was an error while searching",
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
        val allowExplicit = com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager(requireContext()).explicit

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
                ApiManager(requireActivity()).searchAlbums(query, 0, 40, object : RequestNetwork.RequestListener {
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
                ApiManager(requireActivity()).searchSongs(query, 0, 40, object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        if (query != currentQuery || binding?.chipGroup?.checkedChipId != R.id.chip_song) return
                        val songSearch = Gson().fromJson(response, SongSearch::class.java)
                        if (songSearch?.success == true) {
                            val results = songSearch.data?.results ?: emptyList()
                            val allowExplicitSong = com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager(requireContext()).explicit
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
                ApiManager(requireActivity()).searchPlaylists(query, 0, 40, object : RequestNetwork.RequestListener {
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
                ApiManager(requireActivity()).searchArtists(query, 0, 40, object : RequestNetwork.RequestListener {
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
        val allowExplicit = com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager(requireContext()).explicit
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

    private fun setupMoodsGrid() {
        val grid = binding?.root?.findViewById<android.widget.GridLayout>(R.id.search_moods_grid) ?: return
        if (grid.childCount > 0) return
        val moods = listOf(
            Triple("Chill", "Chill Lo-Fi Hits", 0xFF3A4454.toInt()),
            Triple("Commute", "Road Trip Drive", 0xFF564B2C.toInt()),
            Triple("Focus", "Deep Focus Instrumental", 0xFF3C434A.toInt()),
            Triple("Feel good", "Feel Good Happy Hits", 0xFF354F3C.toInt()),
            Triple("Party", "Bollywood Party Hits", 0xFF473758.toInt()),
            Triple("Romance", "Bollywood Romantic Hits", 0xFF583333.toInt()),
            Triple("Sad", "Sad Hindi Songs", 0xFF3B3B45.toInt()),
            Triple("Workout", "Workout Gym Hits", 0xFF573B2A.toInt())
        )
        val density = requireContext().resources.displayMetrics.density
        val padH = (14 * density).toInt()
        val margin = (5 * density).toInt()
        val heightPx = (66 * density).toInt()

        for ((index, entry) in moods.withIndex()) {
            val (label, query, color) = entry
            val card = com.google.android.material.card.MaterialCardView(requireContext()).apply {
                radius = 16 * density
                cardElevation = 0f
                strokeWidth = (0.8f * density).toInt()
                strokeColor = 0x22FFFFFF
                setCardBackgroundColor(color)
                isClickable = true
                isFocusable = true
                layoutParams = android.widget.GridLayout.LayoutParams().apply {
                    width = 0
                    height = heightPx
                    columnSpec = android.widget.GridLayout.spec(index % 2, 1f)
                    rowSpec = android.widget.GridLayout.spec(index / 2)
                    setMargins(margin, margin, margin, margin)
                }
            }
            val tv = TextView(requireContext()).apply {
                text = label
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 15f
                typeface = androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.avenir_next_bold)
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(padH, 0, padH, 0)
            }
            card.addView(tv, android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            ))
            card.setOnClickListener {
                binding?.edittext?.setText(query)
                binding?.edittext?.setSelection(query.length)
                addToHistory(query)
                showData(query)
            }
            grid.addView(card)
        }

        val langGrid = binding?.root?.findViewById<android.widget.GridLayout>(R.id.search_languages_grid) ?: return
        if (langGrid.childCount > 0) return
        val languages = listOf(
            "Hindi" to 0xFF3E3446.toInt(),
            "English" to 0xFF2B4154.toInt(),
            "Punjabi" to 0xFF4F3828.toInt(),
            "Tamil" to 0xFF2D483F.toInt(),
            "Telugu" to 0xFF4B2D39.toInt(),
            "Malayalam" to 0xFF2C4549.toInt(),
            "Kannada" to 0xFF494128.toInt(),
            "Marathi" to 0xFF3F354D.toInt()
        )
        val langHeight = (54 * density).toInt()
        for ((index, pair) in languages.withIndex()) {
            val (lang, color) = pair
            val card = com.google.android.material.card.MaterialCardView(requireContext()).apply {
                radius = 14 * density
                cardElevation = 0f
                strokeWidth = (0.8f * density).toInt()
                strokeColor = 0x22FFFFFF
                setCardBackgroundColor(color)
                isClickable = true
                isFocusable = true
                layoutParams = android.widget.GridLayout.LayoutParams().apply {
                    width = 0
                    height = langHeight
                    columnSpec = android.widget.GridLayout.spec(index % 2, 1f)
                    rowSpec = android.widget.GridLayout.spec(index / 2)
                    setMargins(margin, margin, margin, margin)
                }
            }
            val tv = TextView(requireContext()).apply {
                text = lang
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 14f
                typeface = androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.avenir_next_bold)
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(padH, 0, padH, 0)
            }
            card.addView(tv, android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            ))
            card.setOnClickListener {
                val query = "$lang Top Hits"
                binding?.edittext?.setText(query)
                binding?.edittext?.setSelection(query.length)
                addToHistory(query)
                showData(query)
            }
            langGrid.addView(card)
        }
    }

    fun onNewIntent(intent: Intent) {
        
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(requireActivity() as androidx.appcompat.app.AppCompatActivity)
    }

    override fun onResume() {
        super.onResume()
        if (activity !is MainActivity) {
            val host = activity as? androidx.appcompat.app.AppCompatActivity ?: return
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.syncSelection(host, com.harsh.shah.saavnmp3.utils.BottomNavHelper.Tab.SEARCH)
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(host)
            MiniPlayerHelper.onActivityResume(host)
        }
    }

    override fun onPause() {
        super.onPause()
        if (activity !is MainActivity) {
            (activity as? androidx.appcompat.app.AppCompatActivity)?.let { MiniPlayerHelper.onActivityPause(it) }
        }
    }

    fun backPress(view: View?) {
        if (activity !is MainActivity) activity?.finish()
    }
}
