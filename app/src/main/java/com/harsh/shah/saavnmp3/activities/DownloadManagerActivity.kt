package com.harsh.shah.saavnmp3.activities

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.harsh.shah.saavnmp3.adapters.ActivityDownloadManagerListAdapter
import com.harsh.shah.saavnmp3.adapters.DownloadedCollectionAdapter
import com.harsh.shah.saavnmp3.adapters.SectionHeaderAdapter
import com.harsh.shah.saavnmp3.databinding.ActivityDownloadManagerBinding
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.StoragePermissionHelper
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader
import com.harsh.shah.saavnmp3.utils.applySectionSpanSizes
import androidx.core.view.isVisible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DownloadManagerActivity : AppCompatActivity() {
    private var binding: ActivityDownloadManagerBinding? = null
    private val tracksList = mutableListOf<TrackDownloader.DownloadedTrack>()
    private val playAllTracks = mutableListOf<TrackDownloader.DownloadedTrack>()
    private var collectionFolder: String? = null
    private var collectionTitle: String? = null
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
        refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityDownloadManagerBinding.inflate(layoutInflater)
        setContentView(binding!!.getRoot())
        com.harsh.shah.saavnmp3.utils.MiniPlayerHelper.initMiniPlayer(this)
        com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvOverscanIfNeeded(binding!!.getRoot())
        if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this)) {
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.requestInitialFocus(binding!!.getRoot())
        }

        collectionFolder = intent.getStringExtra("collection_folder")
        collectionTitle = intent.getStringExtra("collection_title")

        val widthDp = resources.configuration.screenWidthDp
        val spanCount = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || widthDp >= 600) {
            maxOf(2, if (widthDp > 0) widthDp / 320 else 2)
        } else {
            1
        }
        binding!!.recyclerView.setLayoutManager(GridLayoutManager(this, spanCount))

        binding!!.btnPlayAllDownloads?.setOnClickListener {
            DownloadedCollectionAdapter.playTracks(this, playAllTracks)
        }
    }

    override fun onResume() {
        super.onResume()
        com.harsh.shah.saavnmp3.utils.MiniPlayerHelper.onActivityResume(this)
        if (!StoragePermissionHelper.hasAccess(this)) {
            if (!permissionRequested) {
                permissionRequested = true
                permissionLauncher.launch(StoragePermissionHelper.requiredPermissions())
            } else {
                refresh()
            }
        } else {
            refresh()
        }
    }

    private fun refresh() {
        lifecycleScope.launch {
            val library = withContext(Dispatchers.IO) {
                TrackDownloader.getDownloadedLibrary(this@DownloadManagerActivity)
            }
            val filteredCollection = collectionFolder?.let { folder ->
                library.collections.firstOrNull { it.folder.name == folder }
            }
            val collections = if (collectionFolder == null) library.collections else emptyList()
            val tracks = filteredCollection?.songs ?: if (collectionFolder == null) {
                library.looseTracks
            } else {
                emptyList()
            }
            render(collections, tracks)
        }
    }

    private fun render(
        collections: List<TrackDownloader.DownloadedCollection>,
        tracks: List<TrackDownloader.DownloadedTrack>
    ) {
        val activityBinding = binding ?: return
        activityBinding.toolbarTitle.text = if (collectionFolder != null) {
            collectionTitle ?: "Downloads"
        } else {
            "Downloads"
        }

        tracksList.clear()
        tracksList.addAll(tracks)
        playAllTracks.clear()
        if (collectionFolder == null) {
            playAllTracks.addAll(collections.flatMap { it.songs })
            playAllTracks.addAll(tracks)
        } else {
            playAllTracks.addAll(tracks)
        }
        activityBinding.btnPlayAllDownloads?.isVisible = playAllTracks.isNotEmpty()
        val trackAdapter = ActivityDownloadManagerListAdapter(tracksList)
        val adapters = mutableListOf<androidx.recyclerview.widget.RecyclerView.Adapter<out androidx.recyclerview.widget.RecyclerView.ViewHolder>>()

        if (collections.isNotEmpty()) {
            adapters.add(SectionHeaderAdapter("Downloaded Collections"))
            adapters.add(
                DownloadedCollectionAdapter(
                    collections,
                    onOpen = { collection ->
                        DownloadedCollectionAdapter.openAsPlaylist(this, collection)
                    },
                    onDelete = { collection ->
                        confirmDeleteCollection(collection)
                    }
                )
            )
        }

        if (tracks.isNotEmpty()) {
            val heading = when {
                collectionFolder != null -> "Songs"
                collections.isNotEmpty() -> "Songs not in a collection"
                else -> "Downloaded Songs"
            }
            adapters.add(SectionHeaderAdapter(heading))
            adapters.add(trackAdapter)
        }

        activityBinding.recyclerView.adapter = if (adapters.isEmpty()) {
            null
        } else {
            ConcatAdapter(*adapters.toTypedArray())
        }
        (activityBinding.recyclerView.layoutManager as? GridLayoutManager)
            ?.applySectionSpanSizes(adapters)

        if (adapters.isEmpty()) {
            val hasPermission = StoragePermissionHelper.hasAccess(this)
            activityBinding.emptyStateContainer?.isVisible = true
            if (!hasPermission) {
                activityBinding.emptyStateTitle?.text = "Storage access required"
                activityBinding.emptyStateSubtitle?.text =
                    "Allow music & audio access so Melotune can find your downloaded songs."
                activityBinding.emptyStateAction?.isVisible = true
                activityBinding.emptyStateAction?.setOnClickListener {
                    permissionLauncher.launch(StoragePermissionHelper.requiredPermissions())
                }
            } else {
                activityBinding.emptyStateTitle?.text = "No downloaded songs yet"
                activityBinding.emptyStateSubtitle?.text =
                    "Songs, albums, and playlists you download will appear here for offline listening."
                activityBinding.emptyStateAction?.isVisible = false
            }
        } else {
            activityBinding.emptyStateContainer?.isVisible = false
        }
    }

    private fun confirmDeleteCollection(collection: TrackDownloader.DownloadedCollection) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Delete ${collection.typeLabel}")
            .setMessage("Delete \"${collection.title}\" and all ${collection.songCount} downloaded songs?")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    val deleted = withContext(Dispatchers.IO) {
                        TrackDownloader.deleteDownloadedCollection(
                            this@DownloadManagerActivity,
                            collection
                        )
                    }
                    if (deleted) {
                        Toast.makeText(
                            this@DownloadManagerActivity,
                            "Collection deleted from device",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    refresh()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onPause() {
        super.onPause()
        com.harsh.shah.saavnmp3.utils.MiniPlayerHelper.onActivityPause(this)
    }

    fun backPress(view: View?) {
        finish()
    }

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
}
