package com.harsh.shah.saavnmp3.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.databinding.BottomSheetSongActionsBinding
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.utils.customview.PlayingIndicatorView

/**
 * Shared Material 3 action sheet and active-track indicator binding for song items.
 */
object SongActionsSheetHelper {

    fun bindPlayingIndicator(
        titleView: TextView?,
        scrimView: View?,
        indicatorView: PlayingIndicatorView?,
        songId: String?
    ) {
        val context = titleView?.context ?: indicatorView?.context ?: return
        val isCurrent = !songId.isNullOrBlank() && songId == MusicPlayerManager.MUSIC_ID
        val primaryColor = ThemeManager.getPrimaryColor(context)
        val normalColor = ContextCompat.getColor(context, R.color.textMain)
        titleView?.setTextColor(if (isCurrent) primaryColor else normalColor)
        scrimView?.visibility = if (isCurrent) View.VISIBLE else View.GONE
        indicatorView?.let { ind ->
            ind.visibility = if (isCurrent) View.VISIBLE else View.GONE
            if (isCurrent) {
                ind.setBarColor(ColorUtils.blendARGB(primaryColor, Color.WHITE, 0.55f))
                ind.setPlaying(MusicPlayerManager.isPlayerPlaying())
            } else {
                ind.setPlaying(false)
            }
        }
    }

    fun show(
        context: Context,
        songId: String?,
        title: String,
        subtitle: String,
        imageUrl: String?,
        onRemoveFromPlaylist: (() -> Unit)? = null
    ) {
        if (songId.isNullOrBlank()) return

        val sheetBinding = BottomSheetSongActionsBinding.inflate(LayoutInflater.from(context))
        sheetBinding.songActionTitle.text = title
        sheetBinding.songActionSubtitle.text = subtitle.ifBlank { "Track" }

        Glide.with(sheetBinding.songActionCover)
            .load(imageUrl?.takeIf { it.isNotBlank() })
            .placeholder(R.drawable.baseline_album_24)
            .error(R.drawable.baseline_album_24)
            .into(sheetBinding.songActionCover)

        val tvDialog = findActivity(context)?.let { TvFocusHelper.showCenteredDialogOrNull(it, sheetBinding.root) }
        val bottomSheet = if (tvDialog == null) {
            BottomSheetDialog(context, R.style.MyBottomSheetDialogTheme).apply {
                setContentView(sheetBinding.root)
            }
        } else {
            null
        }
        val dismiss = {
            tvDialog?.dismiss()
            bottomSheet?.dismiss()
        }

        sheetBinding.actionPlayNext.setOnClickListener {
            dismiss()
            MusicPlayerManager.playNext(songId)
            Toast.makeText(context, "Playing next", Toast.LENGTH_SHORT).show()
        }

        sheetBinding.actionAddQueue.setOnClickListener {
            dismiss()
            MusicPlayerManager.addToQueue(songId)
            Toast.makeText(context, "Added to queue", Toast.LENGTH_SHORT).show()
        }

        sheetBinding.actionAddPlaylist.setOnClickListener {
            dismiss()
            showPlaylistPicker(context, songId, title, subtitle, imageUrl.orEmpty())
        }

        if (onRemoveFromPlaylist != null) {
            sheetBinding.actionRemovePlaylist.visibility = View.VISIBLE
            sheetBinding.actionRemovePlaylist.setOnClickListener {
                dismiss()
                onRemoveFromPlaylist()
            }
        }

        if (tvDialog != null) tvDialog.show() else {
            bottomSheet?.let { ActionMenuSheetHelper.extendToBottomEdge(it) }
            bottomSheet?.show()
        }
    }

    private fun showPlaylistPicker(
        context: Context,
        songId: String,
        title: String,
        subtitle: String,
        imageUrl: String
    ) {
        val spm = SharedPreferenceManager.getInstance(context)
        val libs = spm.savedLibrariesData?.lists
            ?.filterNotNull()
            ?.filter { it.isCreatedByUser && !SharedPreferenceManager.isLikedSongsLibrary(it) }
            .orEmpty()

        if (libs.isEmpty()) {
            Toast.makeText(context, "Create a playlist in Library first", Toast.LENGTH_SHORT).show()
            return
        }

        val names = libs.map { it.name ?: "Playlist" }.toTypedArray()
        MaterialAlertDialogBuilder(context)
            .setTitle("Add to Playlist")
            .setItems(names) { _, which ->
                val chosen = libs.getOrNull(which) ?: return@setItems
                val savedData = spm.savedLibrariesData ?: return@setItems
                val targetIdx = savedData.lists?.indexOfFirst { it?.id == chosen.id } ?: -1
                if (targetIdx < 0) return@setItems
                val target = savedData.lists?.get(targetIdx) ?: return@setItems
                val songObj = SavedLibraries.Library.Songs(songId, title, subtitle, imageUrl)
                val existingSongs = target.songs
                val updatedLib = if (existingSongs == null) {
                    target.copy(songs = mutableListOf(songObj)).also {
                        savedData.lists[targetIdx] = it
                    }
                } else {
                    if (existingSongs.any { it?.id == songId }) {
                        Toast.makeText(context, "Already in \"${target.name}\"", Toast.LENGTH_SHORT).show()
                        return@setItems
                    }
                    existingSongs.add(songObj)
                    target
                }
                spm.savedLibrariesData = savedData
                chosen.id?.let { id ->
                    if (spm.getSavedLibraryDataById(id) != null) {
                        spm.setSavedLibraryDataById(id, updatedLib)
                    }
                }
                Toast.makeText(context, "Added to \"${updatedLib.name}\"", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private tailrec fun findActivity(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }
}
