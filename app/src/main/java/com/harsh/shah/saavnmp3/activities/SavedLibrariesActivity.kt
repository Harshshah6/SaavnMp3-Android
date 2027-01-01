package com.harsh.shah.saavnmp3.activities

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.adapters.DownloadedCollectionAdapter
import com.harsh.shah.saavnmp3.adapters.HorizontalSongsRowAdapter
import com.harsh.shah.saavnmp3.adapters.SavedLibrariesAdapter
import com.harsh.shah.saavnmp3.adapters.SectionHeaderAdapter
import com.harsh.shah.saavnmp3.databinding.ActivitySavedLibrariesBinding
import com.harsh.shah.saavnmp3.databinding.AddNewLibraryBottomSheetBinding
import com.harsh.shah.saavnmp3.databinding.ImportPlaylistBottomSheetBinding
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries.Library
import com.harsh.shah.saavnmp3.utils.ExternalPlaylistFetcher
import com.harsh.shah.saavnmp3.utils.ExternalPlaylistParser
import com.harsh.shah.saavnmp3.utils.MiniPlayerHelper
import com.harsh.shah.saavnmp3.utils.PlaylistTrackMatcher
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader
import com.harsh.shah.saavnmp3.utils.applySectionSpanSizes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.everything.android.ui.overscroll.OverScrollDecoratorHelper
import java.text.SimpleDateFormat
import java.util.Date

class SavedLibrariesActivity : AppCompatActivity() {
    var binding: ActivitySavedLibrariesBinding? = null
    var savedLibraries: SavedLibraries? = null
    private var activeImportDialog: BottomSheetDialog? = null
    private var activeImportBinding: ImportPlaylistBottomSheetBinding? = null
    private var activeImportJob: Job? = null

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val sharedPreferenceManager = SharedPreferenceManager.getInstance(this)
                val savedLibrariesObj = sharedPreferenceManager.savedLibrariesData
                val exportMap = HashMap<String, Any?>()
                exportMap["saved_libraries"] = savedLibrariesObj

                val detailsMap = HashMap<String, String>()
                savedLibrariesObj?.lists?.forEach { lib ->
                    if (lib != null && lib.id != null) {
                        val detailJson = sharedPreferenceManager.getJson(lib.id)
                        if (!detailJson.isNullOrEmpty()) {
                            detailsMap[lib.id] = detailJson
                        }
                    }
                }
                exportMap["libraries_details"] = detailsMap

                val exportJson = com.google.gson.Gson().toJson(exportMap)
                contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(exportJson.toByteArray())
                }
                Snackbar.make(binding!!.getRoot(), "Library exported successfully", Snackbar.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e("SavedLibrariesActivity", "Export failed", e)
                Snackbar.make(binding!!.getRoot(), "Export failed: ${e.message}", Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            handlePickedImportFile(uri)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(this)
        handleIncomingShareIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivitySavedLibrariesBinding.inflate(layoutInflater)
        setContentView(binding!!.getRoot())
        MiniPlayerHelper.initMiniPlayer(this)
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.setup(
            this,
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.Tab.LIBRARY
        ) {
            binding?.recyclerView?.smoothScrollToPosition(0)
        }
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(this)
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.registerTabBackToHome(this)
        com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvOverscanIfNeeded(binding!!.getRoot())
        if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this)) {
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.requestInitialFocus(binding!!.getRoot())
        }

        val widthDp = resources.configuration.screenWidthDp
        val spanCount = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || widthDp >= 600) {
            maxOf(2, if (widthDp > 0) widthDp / 320 else 2)
        } else {
            1
        }
        binding!!.recyclerView.setLayoutManager(GridLayoutManager(this, spanCount))
        OverScrollDecoratorHelper.setUpOverScroll(
            binding!!.recyclerView,
            OverScrollDecoratorHelper.ORIENTATION_VERTICAL
        )

        binding!!.addNewLibrary.setOnClickListener {
            openNewPlaylistSheet()
        }

        binding?.importLibraryBtn?.setOnClickListener {
            showImportPlaylistSheet()
        }

        binding?.moreOptionsBtn?.setOnClickListener {
            val sheet = BottomSheetDialog(this, R.style.MyBottomSheetDialogTheme)
            val sheetView = layoutInflater.inflate(R.layout.bento_library_more_sheet, null)
            sheet.setContentView(sheetView)
            sheetView.findViewById<View>(R.id.bento_lib_stats)?.setOnClickListener {
                sheet.dismiss()
                startActivity(Intent(this, ListeningStatsActivity::class.java))
            }
            sheetView.findViewById<View>(R.id.bento_lib_downloads)?.setOnClickListener {
                sheet.dismiss()
                startActivity(Intent(this, DownloadManagerActivity::class.java))
            }
            sheetView.findViewById<View>(R.id.bento_lib_export)?.setOnClickListener {
                sheet.dismiss()
                exportLauncher.launch("melotune_library.json")
            }
            sheetView.findViewById<View>(R.id.bento_lib_restore)?.setOnClickListener {
                sheet.dismiss()
                importLauncher.launch(arrayOf("application/json", "*/*"))
            }
            sheet.show()
        }

        showData()
        handleIncomingShareIntent(intent)
    }

    private fun openNewPlaylistSheet() {
        val addNewLibraryBottomSheetBinding =
            AddNewLibraryBottomSheetBinding.inflate(layoutInflater)
        val bottomSheetDialog = BottomSheetDialog(this, R.style.MyBottomSheetDialogTheme)
        bottomSheetDialog.setContentView(addNewLibraryBottomSheetBinding.getRoot())
        addNewLibraryBottomSheetBinding.btnOpenImport.setOnClickListener {
            bottomSheetDialog.dismiss()
            showImportPlaylistSheet()
        }
        addNewLibraryBottomSheetBinding.cancel.setOnClickListener {
            bottomSheetDialog.dismiss()
        }
        addNewLibraryBottomSheetBinding.create.setOnClickListener {
            val name = addNewLibraryBottomSheetBinding.edittext.text.toString()
            if (name.isEmpty()) {
                addNewLibraryBottomSheetBinding.edittext.error = "Name cannot be empty"
                return@setOnClickListener
            }
            addNewLibraryBottomSheetBinding.edittext.error = null
            Log.i("SavedLibrariesActivity", "BottomSheetDialog_create: $name")

            val currentTime = System.currentTimeMillis().toString()
            val library = Library(
                "#" + currentTime,
                true,
                false,
                name,
                "",
                "Created on :- " + formatMillis(currentTime.toLong()),
                ArrayList<Library.Songs?>()
            )

            val sharedPreferenceManager: SharedPreferenceManager =
                SharedPreferenceManager.getInstance(this)
            sharedPreferenceManager.addLibraryToSavedLibraries(library)
            Snackbar.make(
                binding!!.getRoot(),
                "Library added successfully",
                Snackbar.LENGTH_SHORT
            ).show()

            bottomSheetDialog.dismiss()
            showData(sharedPreferenceManager)
        }
        bottomSheetDialog.show()
    }

    private fun handleIncomingShareIntent(incoming: Intent?) {
        if (incoming?.action != Intent.ACTION_SEND) return
        val sharedText = incoming.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (sharedText.isBlank()) return
        incoming.removeExtra(Intent.EXTRA_TEXT)
        binding?.root?.post {
            showImportPlaylistSheet(prefillInput = sharedText)
        }
    }

    private fun showImportPlaylistSheet(prefillInput: String? = null) {
        if (isFinishing || isDestroyed) return
        activeImportDialog?.dismiss()

        val sheetBinding = ImportPlaylistBottomSheetBinding.inflate(layoutInflater)
        val dialog = BottomSheetDialog(this, R.style.MyBottomSheetDialogTheme)
        dialog.setContentView(sheetBinding.root)
        activeImportDialog = dialog
        activeImportBinding = sheetBinding

        if (!prefillInput.isNullOrBlank()) {
            sheetBinding.sourceInput.setText(prefillInput)
        }

        sheetBinding.btnPaste.setOnClickListener {
            val cm = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
            if (clipText.isNotEmpty()) {
                sheetBinding.sourceInput.setText(clipText)
                sheetBinding.sourceInputLayout.error = null
            } else {
                Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            }
        }

        sheetBinding.btnPickFile.setOnClickListener {
            importLauncher.launch(
                arrayOf(
                    "text/csv",
                    "text/comma-separated-values",
                    "text/plain",
                    "application/json",
                    "audio/x-mpegurl",
                    "*/*"
                )
            )
        }

        sheetBinding.btnCancel.setOnClickListener {
            activeImportJob?.cancel()
            dialog.dismiss()
        }

        dialog.setOnDismissListener {
            activeImportJob?.cancel()
            activeImportJob = null
            if (activeImportDialog == dialog) {
                activeImportDialog = null
                activeImportBinding = null
            }
        }

        sheetBinding.btnImport.setOnClickListener {
            val rawInput = sheetBinding.sourceInput.text?.toString()?.trim().orEmpty()
            if (rawInput.isEmpty()) {
                sheetBinding.sourceInputLayout.error = "Paste a playlist URL or song list"
                return@setOnClickListener
            }
            sheetBinding.sourceInputLayout.error = null
            val customName = sheetBinding.playlistNameInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val extractedUrl = ExternalPlaylistParser.extractFirstHttpUrl(rawInput)
            startImportFlow(
                sheetBinding = sheetBinding,
                dialog = dialog,
                customName = customName,
                sourceUrl = extractedUrl
            ) {
                if (extractedUrl != null) {
                    ExternalPlaylistFetcher.fetchFromUrl(extractedUrl)
                } else {
                    ExternalPlaylistParser.parseStructuredTextOrCsv(rawInput, customName)
                        ?: throw IllegalArgumentException(
                            "Could not parse tracks from the pasted text. Try 'Song Name - Artist Name' on each line or a CSV export."
                        )
                }
            }
        }

        dialog.show()
    }

    private fun handlePickedImportFile(uri: Uri) {
        lifecycleScope.launch {
            val (displayName, content) = withContext(Dispatchers.IO) {
                val name = resolveFileDisplayName(uri)
                val body = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                name to body
            }
            if (content.isBlank()) {
                Toast.makeText(this@SavedLibrariesActivity, "Selected file is empty", Toast.LENGTH_SHORT).show()
                return@launch
            }

            if (tryImportMelotuneBackupJson(content)) {
                activeImportDialog?.dismiss()
                return@launch
            }

            val suggestedTitle = displayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
            val sheetBinding = activeImportBinding
            val dialog = activeImportDialog
            if (sheetBinding == null || dialog == null || !dialog.isShowing) {
                showImportPlaylistSheet()
            }
            val targetBinding = activeImportBinding ?: return@launch
            val targetDialog = activeImportDialog ?: return@launch
            val customName = targetBinding.playlistNameInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?: suggestedTitle
            if (targetBinding.playlistNameInput.text.isNullOrBlank() && !suggestedTitle.isNullOrBlank()) {
                targetBinding.playlistNameInput.setText(suggestedTitle)
            }

            startImportFlow(
                sheetBinding = targetBinding,
                dialog = targetDialog,
                customName = customName
            ) {
                ExternalPlaylistParser.parseStructuredTextOrCsv(content, suggestedTitle)
                    ?: throw IllegalArgumentException(
                        "Unsupported file format. Choose a CSV (Spotify Exportify/TuneMyMusic/Soundiiz), M3U, TXT track list, or Melotune JSON backup."
                    )
            }
        }
    }

    private fun tryImportMelotuneBackupJson(rawText: String): Boolean {
        val trimmed = rawText.trim()
        if (trimmed.startsWith("{") && trimmed.contains("\"formatVersion\"") && trimmed.contains("\"savedLibraries\"")) {
            return runCatching {
                com.harsh.shah.saavnmp3.utils.AutoBackupManager.restoreFromJson(this, trimmed)
                showData(SharedPreferenceManager.getInstance(this))
                Snackbar.make(binding!!.getRoot(), "Full Melotune backup restored", Snackbar.LENGTH_SHORT).show()
                true
            }.getOrDefault(false)
        }
        if (!trimmed.startsWith("{") || !trimmed.contains("\"saved_libraries\"")) {
            return false
        }
        return runCatching {
            val gson = com.google.gson.Gson()
            val type = object : com.google.gson.reflect.TypeToken<HashMap<String, Any?>>() {}.type
            val importMap = gson.fromJson<HashMap<String, Any?>>(trimmed, type) ?: return false
            if (!importMap.containsKey("saved_libraries")) return false

            val savedLibrariesJson = gson.toJson(importMap["saved_libraries"])
            val importedSavedLibraries = gson.fromJson(savedLibrariesJson, SavedLibraries::class.java)
            val detailsJson = gson.toJson(importMap["libraries_details"])
            val importedDetails = gson.fromJson<HashMap<String, String>>(
                detailsJson,
                object : com.google.gson.reflect.TypeToken<HashMap<String, String>>() {}.type
            )

            val sharedPreferenceManager = SharedPreferenceManager.getInstance(this)
            val currentSavedLibraries = sharedPreferenceManager.savedLibrariesData ?: SavedLibraries(ArrayList())
            val currentLists = currentSavedLibraries.lists ?: ArrayList()

            importedSavedLibraries?.lists?.forEach { importedLib ->
                if (importedLib != null && importedLib.id != null) {
                    if (currentLists.none { it?.id == importedLib.id }) {
                        currentLists.add(importedLib)
                    }
                    val detailJson = importedDetails?.get(importedLib.id)
                    if (!detailJson.isNullOrEmpty()) {
                        sharedPreferenceManager.putJson(importedLib.id, detailJson)
                    }
                }
            }

            sharedPreferenceManager.savedLibrariesData = SavedLibraries(currentLists)
            showData(sharedPreferenceManager)
            Snackbar.make(binding!!.getRoot(), "Library backup imported", Snackbar.LENGTH_SHORT).show()
            true
        }.getOrDefault(false)
    }

    private fun startImportFlow(
        sheetBinding: ImportPlaylistBottomSheetBinding,
        dialog: BottomSheetDialog,
        customName: String?,
        sourceUrl: String? = null,
        extractPlaylist: suspend () -> ExternalPlaylistParser.ParsedExternalPlaylist
    ) {
        if (activeImportJob?.isActive == true) return

        fun setLoadingUi(loading: Boolean) {
            sheetBinding.progressContainer.visibility = if (loading) View.VISIBLE else View.GONE
            sheetBinding.btnImport.isEnabled = !loading
            sheetBinding.btnPickFile.isEnabled = !loading
            sheetBinding.btnPaste.isEnabled = !loading
            sheetBinding.sourceInput.isEnabled = !loading
            sheetBinding.playlistNameInput.isEnabled = !loading
            dialog.setCancelable(!loading)
        }

        setLoadingUi(true)
        sheetBinding.importProgressBar.isIndeterminate = true
        sheetBinding.importStatusText.text = "Reading playlist tracks..."

        activeImportJob = lifecycleScope.launch {
            try {
                val parsed = extractPlaylist()
                if (parsed.tracks.isEmpty()) {
                    throw IllegalStateException("No tracks were found in this playlist.")
                }

                sheetBinding.importProgressBar.isIndeterminate = false
                sheetBinding.importProgressBar.max = parsed.tracks.size
                sheetBinding.importProgressBar.progress = 0
                sheetBinding.importStatusText.text =
                    "Found ${parsed.tracks.size} tracks from ${parsed.source.label}. Matching..."

                val matchResult = PlaylistTrackMatcher.matchTracks(
                    this@SavedLibrariesActivity,
                    parsed.tracks
                ) { progress ->
                    sheetBinding.importProgressBar.progress = progress.processed
                    sheetBinding.importStatusText.text =
                        "Matching ${progress.processed} / ${progress.total} (${progress.matched} matched) • ${progress.currentTrack}"
                }

                if (matchResult.matchedSongs.isEmpty()) {
                    setLoadingUi(false)
                    MaterialAlertDialogBuilder(this@SavedLibrariesActivity)
                        .setTitle("No Matches Found")
                        .setMessage("Found ${parsed.tracks.size} tracks, but none matched tracks in the catalog. Check your internet connection or try editing the track names.")
                        .setPositiveButton("OK", null)
                        .show()
                    return@launch
                }

                val finalName = customName ?: parsed.title.ifBlank { "Imported Playlist" }
                val coverUrl = parsed.coverUrl?.takeIf { it.isNotBlank() }
                    ?: matchResult.matchedSongs.firstOrNull { !it.image.isNullOrBlank() }?.image
                    ?: ""
                val libraryId = "#${System.currentTimeMillis()}"
                val newLibrary = Library(
                    libraryId,
                    true,
                    false,
                    finalName,
                    coverUrl,
                    "Imported from ${parsed.source.label} • ${matchResult.matchedSongs.size} songs",
                    matchResult.matchedSongs.toMutableList<Library.Songs?>(),
                    sourceUrl = sourceUrl,
                    sourcePlatform = parsed.source.label,
                    autoSync = false
                )

                val prefs = SharedPreferenceManager.getInstance(this@SavedLibrariesActivity)
                prefs.addLibraryToSavedLibraries(newLibrary)
                prefs.setSavedLibraryDataById(libraryId, newLibrary)

                dialog.dismiss()
                showData(prefs)
                showImportSummaryDialog(finalName, parsed.source.label, parsed.tracks.size, matchResult)
            } catch (_: CancellationException) {
                setLoadingUi(false)
            } catch (e: Exception) {
                Log.w("SavedLibrariesActivity", "External playlist import failed", e)
                setLoadingUi(false)
                MaterialAlertDialogBuilder(this@SavedLibrariesActivity)
                    .setTitle("Could Not Import Playlist")
                    .setMessage(e.message ?: "Unable to import this playlist.")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }

    private fun showImportSummaryDialog(
        playlistName: String,
        sourceLabel: String,
        totalExtracted: Int,
        result: PlaylistTrackMatcher.MatchResult
    ) {
        if (result.unmatchedTracks.isEmpty()) {
            Snackbar.make(
                binding!!.getRoot(),
                "Imported \"$playlistName\" (${result.matchedSongs.size} songs)",
                Snackbar.LENGTH_LONG
            ).show()
            return
        }

        val skippedPreview = result.unmatchedTracks.take(8).joinToString("\n") { seed ->
            if (seed.artist.isNotBlank()) "• ${seed.title} — ${seed.artist}" else "• ${seed.title}"
        }
        val extraCount = (result.unmatchedTracks.size - 8).coerceAtLeast(0)
        val message = buildString {
            append("Imported ${result.matchedSongs.size} of $totalExtracted tracks from $sourceLabel into \"$playlistName\".\n\n")
            append("Couldn't find (${result.unmatchedTracks.size}):\n")
            append(skippedPreview)
            if (extraCount > 0) append("\n...and $extraCount more")
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Playlist Imported")
            .setMessage(message)
            .setPositiveButton("Done", null)
            .show()
    }

    private fun resolveFileDisplayName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    private fun formatMillis(millis: Long): String {
        val date = Date(millis)
        @SuppressLint("SimpleDateFormat") val simpleDateFormat =
            SimpleDateFormat("MM-dd-yyyy HH:mm a")
        return simpleDateFormat.format(date)
    }


    private fun showData(
        sharedPreferenceManager: SharedPreferenceManager = SharedPreferenceManager.getInstance(
            this
        )
    ) {
        val libs = sharedPreferenceManager.savedLibrariesData
        savedLibraries = libs

        lifecycleScope.launch {
            val downloadedCollections = withContext(Dispatchers.IO) {
                TrackDownloader.getDownloadedCollections(this@SavedLibrariesActivity)
            }
            val libraryList = libs?.lists ?: mutableListOf()
            val recentSongs = sharedPreferenceManager.getRecentlyPlayed()
            val adapters = mutableListOf<RecyclerView.Adapter<out RecyclerView.ViewHolder>>()

            val (likedPlaylists, nonLikedPlaylists) = libraryList
                .filterNotNull()
                .partition { SharedPreferenceManager.isLikedSongsLibrary(it) }

            if (nonLikedPlaylists.isNotEmpty() || downloadedCollections.isNotEmpty() || likedPlaylists.isNotEmpty()) {
                adapters.add(SectionHeaderAdapter("Your Playlists"))
                if (nonLikedPlaylists.isNotEmpty()) {
                    adapters.add(
                        SavedLibrariesAdapter(
                            nonLikedPlaylists.toMutableList(),
                            allowReorder = true,
                            onDataChanged = { showData(sharedPreferenceManager) },
                            onSyncRequested = { lib -> syncImportedPlaylist(lib, silent = false) }
                        )
                    )
                }
                if (downloadedCollections.isNotEmpty()) {
                    adapters.add(
                        DownloadedCollectionAdapter(
                            downloadedCollections,
                            onOpen = { openDownloadedCollection(it) },
                            onDelete = { confirmDeleteDownloadedCollection(it) }
                        )
                    )
                }
                if (likedPlaylists.isNotEmpty()) {
                    adapters.add(
                        SavedLibrariesAdapter(
                            likedPlaylists.toMutableList(),
                            allowReorder = false,
                            onDataChanged = { showData(sharedPreferenceManager) }
                        )
                    )
                }
            }
            if (recentSongs.isNotEmpty()) {
                val recentItems = recentSongs.map<SavedLibraries.Library.Songs, AlbumItem?> { song ->
                    AlbumItem(song.title ?: "", song.description ?: "", song.image ?: "", song.id)
                }.toMutableList()
                adapters.add(SectionHeaderAdapter("Recently Played"))
                adapters.add(HorizontalSongsRowAdapter(recentItems))
            }

            binding?.emptyListTv?.visibility = if (adapters.isEmpty()) View.VISIBLE else View.GONE
            binding?.recyclerView?.adapter = if (adapters.isEmpty()) {
                null
            } else {
                ConcatAdapter(*adapters.toTypedArray())
            }
            (binding?.recyclerView?.layoutManager as? GridLayoutManager)
                ?.applySectionSpanSizes(adapters)

            if (!hasAutoSyncedThisSession) {
                hasAutoSyncedThisSession = true
                nonLikedPlaylists
                    .filter { it.autoSync && !it.sourceUrl.isNullOrBlank() }
                    .forEach { lib -> syncImportedPlaylist(lib, silent = true) }
            }
        }
    }

    private var hasAutoSyncedThisSession = false

    private fun syncImportedPlaylist(library: Library, silent: Boolean) {
        val url = library.sourceUrl?.takeIf { it.isNotBlank() } ?: return
        val libraryId = library.id ?: return
        if (!silent) {
            binding?.getRoot()?.let {
                Snackbar.make(it, "Syncing \"${library.name.orEmpty()}\"...", Snackbar.LENGTH_SHORT).show()
            }
        }
        lifecycleScope.launch {
            try {
                val parsed = ExternalPlaylistFetcher.fetchFromUrl(url)
                if (parsed.tracks.isEmpty()) return@launch
                val matchResult = PlaylistTrackMatcher.matchTracks(this@SavedLibrariesActivity, parsed.tracks) {}
                if (matchResult.matchedSongs.isEmpty()) return@launch

                val prefs = SharedPreferenceManager.getInstance(this@SavedLibrariesActivity)
                val updated = library.copy(
                    songs = matchResult.matchedSongs.toMutableList<Library.Songs?>(),
                    description = "Imported from ${parsed.source.label} • ${matchResult.matchedSongs.size} songs",
                    image = parsed.coverUrl?.takeIf { it.isNotBlank() }
                        ?: library.image?.takeIf { it.isNotBlank() }
                        ?: matchResult.matchedSongs.firstOrNull { !it.image.isNullOrBlank() }?.image
                )
                prefs.updateLibrary(updated)
                if (!isFinishing && !isDestroyed) {
                    showData(prefs)
                    if (!silent) {
                        binding?.getRoot()?.let {
                            Snackbar.make(
                                it,
                                "Synced \"${updated.name.orEmpty()}\" (${matchResult.matchedSongs.size} songs)",
                                Snackbar.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("SavedLibrariesActivity", "Auto/manual playlist sync failed for $libraryId", e)
                if (!silent && !isFinishing && !isDestroyed) {
                    binding?.getRoot()?.let {
                        Snackbar.make(it, "Sync failed: ${e.message ?: "Network error"}", Snackbar.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun openDownloadedCollection(collection: TrackDownloader.DownloadedCollection) {
        DownloadedCollectionAdapter.openAsPlaylist(this, collection)
    }

    private fun confirmDeleteDownloadedCollection(
        collection: TrackDownloader.DownloadedCollection
    ) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Delete ${collection.typeLabel}")
            .setMessage("Delete \"${collection.title}\" and all ${collection.songCount} downloaded songs?")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    val deleted = withContext(Dispatchers.IO) {
                        TrackDownloader.deleteDownloadedCollection(
                            this@SavedLibrariesActivity,
                            collection
                        )
                    }
                    if (deleted) {
                        Toast.makeText(
                            this@SavedLibrariesActivity,
                            "Collection deleted from device",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    showData()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.syncSelection(
            this,
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.Tab.LIBRARY
        )
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(this)
        showData()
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
