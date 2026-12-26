package com.harsh.shah.saavnmp3.activities

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.adapters.ActivityArtistProfileTopAlbumsAdapter
import com.harsh.shah.saavnmp3.adapters.ActivityArtistProfileTopSongsAdapter
import com.harsh.shah.saavnmp3.adapters.ActivitySeeMoreListAdapter
import com.harsh.shah.saavnmp3.databinding.ActivityArtistProfileBinding
import com.harsh.shah.saavnmp3.model.BasicDataRecord
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.AlbumsSearch
import com.harsh.shah.saavnmp3.records.ArtistAllSongs
import com.harsh.shah.saavnmp3.records.ArtistSearch
import com.harsh.shah.saavnmp3.records.SongResponse
import com.harsh.shah.saavnmp3.records.SongResponse.Album
import com.harsh.shah.saavnmp3.records.SongResponse.DownloadUrl
import com.harsh.shah.saavnmp3.records.SongResponse.Lyrics
import com.harsh.shah.saavnmp3.records.SongResponse.Song
import com.harsh.shah.saavnmp3.utils.MiniPlayerHelper
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.attachSnapHelper
import com.bumptech.glide.Glide
import com.harsh.shah.saavnmp3.R

class ArtistProfileActivity : AppCompatActivity() {
    private val TAG = "ArtistProfileActivity"
    var binding: ActivityArtistProfileBinding? = null
    private var currentTopSongs: MutableList<Song?> = mutableListOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityArtistProfileBinding.inflate(layoutInflater)
        setContentView(binding!!.getRoot())
        MiniPlayerHelper.initMiniPlayer(this)

        setSupportActionBar(binding!!.collapsingToolbar)
        if (supportActionBar != null) supportActionBar!!.setDisplayShowTitleEnabled(false)
        binding!!.collapsingToolbarLayout.setExpandedTitleColor(getResources().getColor(android.R.color.transparent))

        com.harsh.shah.saavnmp3.utils.EdgeToEdgeHelper.enableTransparentSystemBars(this, forceDarkIconsOff = true)

        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        supportActionBar!!.setDisplayShowHomeEnabled(true)

        //        binding.collapsingToolbarLayout.setTitle("Artist Name");
        binding!!.collapsingToolbarAppbarlayout.addOnOffsetChangedListener { _: AppBarLayout?, verticalOffset: Int ->
//            if (verticalOffset == 0) {} else {}
        }

        binding!!.topSongsRecyclerview.layoutManager =
            androidx.recyclerview.widget.GridLayoutManager(this, 3, androidx.recyclerview.widget.GridLayoutManager.HORIZONTAL, false)
        binding!!.topAlbumsRecyclerview.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding!!.topSinglesRecyclerview.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        val padH = (12 * resources.displayMetrics.density).toInt()
        binding!!.topSongsRecyclerview.setPadding(padH, 0, padH, 0)
        binding!!.topSongsRecyclerview.clipToPadding = false
        binding!!.topAlbumsRecyclerview.setPadding(padH, 0, padH, 0)
        binding!!.topAlbumsRecyclerview.clipToPadding = false
        binding!!.topSinglesRecyclerview.setPadding(padH, 0, padH, 0)
        binding!!.topSinglesRecyclerview.clipToPadding = false
        binding!!.topSongsRecyclerview.isNestedScrollingEnabled = false
        binding!!.topAlbumsRecyclerview.isNestedScrollingEnabled = false
        binding!!.topSinglesRecyclerview.isNestedScrollingEnabled = false

        binding!!.topSongsSeeMore.setOnClickListener { v: View? ->
            startActivity(
                Intent(this@ArtistProfileActivity, SeeMoreActivity::class.java).putExtra(
                        "id",
                        artistId
                    ).putExtra("type", ActivitySeeMoreListAdapter.Mode.TOP_SONGS.name)
                    .putExtra("artist_name", binding!!.artistName.text.toString())
            )
        }
        binding!!.topSongsSort.setOnClickListener {
            showSongSortDialog()
        }
        binding!!.topAlbumsSeeMore.setOnClickListener {
            startActivity(
                Intent(this@ArtistProfileActivity, SeeMoreActivity::class.java).putExtra(
                        "id",
                        artistId
                    ).putExtra("type", ActivitySeeMoreListAdapter.Mode.TOP_ALBUMS.name)
                    .putExtra("artist_name", binding!!.artistName.text.toString())
            )
        }
        binding!!.topSinglesSeeMore.visibility = View.GONE

        //binding.topSinglesSeeMore.setOnClickListener(v -> startActivity(seeMoreIntent.putExtra("type", ActivitySeeMoreListAdapter.Mode.TOP_SINGLES.name())));
        showShimmerData()
        showData()
    }

    override fun onResume() {
        super.onResume()
        MiniPlayerHelper.onActivityResume(this)
    }

    override fun onPause() {
        super.onPause()
        MiniPlayerHelper.onActivityPause(this)
    }

    private var artistId = "9999"
    private var artistSearch: ArtistSearch? = null

    fun showData() {
        if (intent.extras == null) return
        Log.i(TAG, "showData: " + intent.extras)
        val artist = intent.extras!!.getString("data", "null")
        val apiManager = ApiManager(this)
        val responseListener: RequestNetwork.RequestListener =
            object : RequestNetwork.RequestListener {
                val sharedPreferenceManager: SharedPreferenceManager =
                    SharedPreferenceManager.getInstance(this@ArtistProfileActivity)

                override fun onResponse(
                    tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?
                ) {
                    try {
                        artistSearch = Gson().fromJson(response, ArtistSearch::class.java)
                        Log.i(TAG, "onResponse: $response")
                        val id = artistSearch?.data?.id
                        if (id != null) {
                            sharedPreferenceManager.setArtistData(id, artistSearch)
                            Log.i(TAG, "onResponse: " + sharedPreferenceManager.getArtistData(id))
                        }
                        display()
                    } catch (e: Exception) {
                        Log.e(TAG, "onResponse: ", e)
                        finish()
                    }
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    Log.i(TAG, "onErrorResponse: $message")
                    if (artistId != "9999") {
                        val offlineData = sharedPreferenceManager.getArtistData(artistId)
                        if (offlineData != null) {
                            artistSearch = offlineData
                            display()
                        }
                    }
                }
            }

        if ((artist.startsWith("http") || artist.startsWith("www")) && artist.contains("jiosaavn.com")) {
            apiManager.retrieveArtistsByLink(artist, null, null, null, null, null, responseListener)
            return
        }

        val artistItem = Gson().fromJson(artist, BasicDataRecord::class.java) ?: return
        artistId = artistItem.id ?: ""

        Glide.with(binding!!.artistImg).load(artistItem.image).into(binding!!.artistImg)
        binding!!.artistName.text = artistItem.title()
        binding!!.collapsingToolbarLayout.title = artistItem.title()

        apiManager.retrieveArtistById(artistId, responseListener)
    }

    private fun display() {
        Log.i(TAG, "display: $artistSearch")
        if (artistSearch?.success == true && artistSearch?.data != null) {
            val data = artistSearch!!.data!!
            if (!data.image.isNullOrEmpty()) {
                Glide.with(binding!!.artistImg).load(data.image[data.image.size - 1]?.url ?: "")
                    .into(binding!!.artistImg)
            }
            binding!!.artistName.text = data.name()
            binding!!.collapsingToolbarLayout.title = data.name()
            currentTopSongs = (data.topSongs ?: mutableListOf()).toMutableList()
            val validTopSongIds = currentTopSongs.mapNotNull { it?.id?.takeIf { id -> id != "<shimmer>" } }
            val songCount = validTopSongIds.size
            val albumCount = data.topAlbums?.size ?: 0
            findViewById<android.widget.TextView>(R.id.artist_subtitle)?.text = when {
                songCount > 0 && albumCount > 0 -> "$songCount Top Songs • $albumCount Albums"
                songCount > 0 -> "$songCount Top Songs"
                else -> "Artist"
            }
            findViewById<View>(R.id.artist_play_btn)?.setOnClickListener {
                if (validTopSongIds.isEmpty()) return@setOnClickListener
                com.harsh.shah.saavnmp3.utils.MusicPlayerManager.cancelAutoplay()
                com.harsh.shah.saavnmp3.utils.MusicPlayerManager.trackQueue?.clear()
                com.harsh.shah.saavnmp3.utils.MusicPlayerManager.trackQueue?.addAll(validTopSongIds)
                com.harsh.shah.saavnmp3.utils.MusicPlayerManager.track_position = 0
                startActivity(
                    Intent(this, MusicOverviewActivity::class.java)
                        .putExtra("id", validTopSongIds.first())
                )
            }
            findViewById<View>(R.id.artist_latest_release_card)?.visibility = View.GONE
            binding!!.topSongsRecyclerview.setAdapter(
                ActivityArtistProfileTopSongsAdapter(
                    currentTopSongs
                )
            )
            binding!!.topAlbumsRecyclerview.setAdapter(
                ActivityArtistProfileTopAlbumsAdapter(
                    data.topAlbums ?: mutableListOf()
                )
            )
            binding!!.topSinglesRecyclerview.setAdapter(
                ActivityArtistProfileTopAlbumsAdapter(
                    data.singles ?: mutableListOf()
                )
            )
        }
    }

    fun showShimmerData() {
        val shimmerData: MutableList<Song?> = shimmerData
        val shimmerDataAlbum: MutableList<AlbumsSearch.Data.Results?> = ArrayList()
        for (i in 0..10) {
            shimmerDataAlbum.add(
                AlbumsSearch.Data.Results(
                    "<shimmer>", null, null, null, 0, null, 0, null, false, null, null
                )
            )
        }

        binding!!.topSongsRecyclerview.setAdapter(ActivityArtistProfileTopSongsAdapter(shimmerData))
        binding!!.topAlbumsRecyclerview.setAdapter(
            ActivityArtistProfileTopAlbumsAdapter(
                shimmerDataAlbum
            )
        )
        binding!!.topSinglesRecyclerview.setAdapter(
            ActivityArtistProfileTopAlbumsAdapter(
                shimmerDataAlbum
            )
        )

        val offlineData: ArtistSearch? =
            SharedPreferenceManager.getInstance(this).getArtistData(artistId)
        if (offlineData != null) {
            artistSearch = offlineData
            display()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    fun backPress(v: View?) {
        finish()
    }

    private fun showSongSortDialog() {
        val sortOptions = arrayOf("Popularity", "Latest", "Alphabetical (A to Z)")
        MaterialAlertDialogBuilder(this)
            .setTitle("Sort Songs")
            .setItems(sortOptions) { _, which ->
                val sortBy = when (which) {
                    0 -> ApiManager.SortBy.popularity
                    1 -> ApiManager.SortBy.latest
                    2 -> ApiManager.SortBy.alphabetical
                    else -> ApiManager.SortBy.popularity
                }
                val sortOrder = when (which) {
                    2 -> ApiManager.SortOrder.asc
                    else -> ApiManager.SortOrder.desc
                }

                // In-memory sort for instant UI update
                when (which) {
                    0 -> currentTopSongs.sortByDescending { it?.playCount ?: 0 }
                    1 -> currentTopSongs.sortByDescending { it?.year?.toIntOrNull() ?: 0 }
                    2 -> currentTopSongs.sortBy { it?.name()?.lowercase() ?: "" }
                }
                binding!!.topSongsRecyclerview.adapter = ActivityArtistProfileTopSongsAdapter(currentTopSongs)

                // API fetch for complete sorted list
                if (artistId.isNotBlank()) {
                    val apiManager = ApiManager(this@ArtistProfileActivity)
                    apiManager.retrieveArtistSongs(
                        artistId,
                        0,
                        sortBy,
                        sortOrder,
                        object : RequestNetwork.RequestListener {
                            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                                try {
                                    val artistAllSongs = Gson().fromJson(response, ArtistAllSongs::class.java)
                                    val songs = artistAllSongs?.data?.songs
                                    if (artistAllSongs?.success == true && !songs.isNullOrEmpty()) {
                                        currentTopSongs = songs.take(10).toMutableList()
                                        binding!!.topSongsRecyclerview.adapter = ActivityArtistProfileTopSongsAdapter(currentTopSongs)
                                    }
                                } catch (e: Exception) {
                                    Log.w(TAG, "Error parsing sorted songs: ${e.message}")
                                }
                            }

                            override fun onErrorResponse(tag: String?, message: String?) {
                                Log.w(TAG, "Sort songs fetch failed: $message")
                            }
                        }
                    )
                }
            }
            .show()
    }

    companion object {
        private val shimmerData: MutableList<Song?>
            get() {
                val shimmerData: MutableList<Song?> = ArrayList()
                for (i in 0..10) {
                    shimmerData.add(
                        Song(
                            "<shimmer>",
                            "",
                            "",
                            "",
                            "",
                            0.0,
                            "",
                            false,
                            0,
                            "",
                            false,
                            "",
                            Lyrics("", "", ""),
                            "",
                            "",
                            Album("", "", ""),
                            SongResponse.Artists(
                                ArrayList(),
                                ArrayList(),
                                ArrayList()
                            ),
                            ArrayList(),
                            ArrayList()
                        )
                    )
                }
                return shimmerData
            }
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
