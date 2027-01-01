package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.ListActivity
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries.Library
import com.harsh.shah.saavnmp3.utils.MotionHelper
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.TvFocusHelper
import java.util.Collections

class SavedLibrariesAdapter(
    val data: MutableList<Library?>,
    private val isBoxLayout: Boolean = false,
    private val allowReorder: Boolean = false,
    private val onDataChanged: (() -> Unit)? = null,
    private val onSyncRequested: ((Library) -> Unit)? = null
) : RecyclerView.Adapter<SavedLibrariesAdapter.ViewHolder>() {

    fun attachDragHelper(recyclerView: RecyclerView) {
        if (!allowReorder || isBoxLayout) return
        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN,
            0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from !in data.indices || to !in data.indices) return false
                Collections.swap(data, from, to)
                notifyItemMoved(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                viewHolder.itemView.alpha = 1f
                val prefs = SharedPreferenceManager.getInstance(recyclerView.context)
                prefs.reorderNonLikedLibraries(data.filterNotNull())
            }

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                    viewHolder?.itemView?.alpha = 0.72f
                }
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(recyclerView)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val layoutRes = if (isBoxLayout) R.layout.activity_main_songs_item else R.layout.activity_list_song_item
        val v = View.inflate(parent.context, layoutRes, null)
        v.layoutParams = if (isBoxLayout) {
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        } else {
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        return ViewHolder(v, isBoxLayout)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val library = data[position] ?: return
        holder.title.text = library.name
        holder.artist.text = library.description
        MotionHelper.applyPressScale(holder.itemView, 0.96f)

        if (isBoxLayout && TvFocusHelper.isTvDevice(holder.itemView.context)) {
            TvFocusHelper.applyTvFocusScale(holder.itemView)
        }

        val coverUrl = library.image?.takeIf { it.isNotBlank() }
            ?: library.songs?.firstOrNull { it?.image?.isNotBlank() == true }?.image
        holder.coverImage?.let { img ->
            if (!coverUrl.isNullOrBlank()) {
                Glide.with(img)
                    .load(coverUrl)
                    .placeholder(R.drawable.baseline_album_24)
                    .error(R.drawable.baseline_album_24)
                    .into(img)
            } else {
                img.setImageResource(R.drawable.baseline_album_24)
            }
        }

        holder.itemView.findViewById<ImageView>(R.id.more)?.setOnClickListener { v ->
            val adapterPos = holder.bindingAdapterPosition
            if (adapterPos !in data.indices) return@setOnClickListener
            val currentLib = data[adapterPos] ?: return@setOnClickListener
            showPlaylistOptionsSheet(v, currentLib, adapterPos, coverUrl)
        }

        holder.itemView.setOnLongClickListener { v ->
            val adapterPos = holder.bindingAdapterPosition
            if (adapterPos !in data.indices) return@setOnLongClickListener false
            val currentLib = data[adapterPos] ?: return@setOnLongClickListener false
            showPlaylistOptionsSheet(v, currentLib, adapterPos, coverUrl)
            true
        }

        holder.itemView.setOnClickListener { v ->
            val albumItem = AlbumItem(
                library.name,
                library.description,
                coverUrl,
                library.id
            )
            val intent = Intent(v.context, ListActivity::class.java)
                .putExtra("id", library.id)
                .putExtra("data", Gson().toJson(albumItem))
            if (library.isCreatedByUser) {
                intent.putExtra("type", "playlist").putExtra("createdByUser", true)
            } else {
                intent.putExtra("type", if (library.isAlbum) "album" else "playlist")
            }
            v.context.startActivity(intent)
        }
    }

    private fun showPlaylistOptionsSheet(
        anchor: View,
        library: Library,
        adapterPos: Int,
        coverUrl: String?
    ) {
        val context = anchor.context
        val prefs = SharedPreferenceManager.getInstance(context)
        val sheet = BottomSheetDialog(context, R.style.MyBottomSheetDialogTheme)
        val sheetView = LayoutInflater.from(context).inflate(R.layout.playlist_item_options_sheet, null)
        sheet.setContentView(sheetView)

        val coverImg = sheetView.findViewById<ImageView>(R.id.coverImage)
        if (!coverUrl.isNullOrBlank()) {
            Glide.with(coverImg)
                .load(coverUrl)
                .placeholder(R.drawable.baseline_album_24)
                .error(R.drawable.baseline_album_24)
                .into(coverImg)
        } else {
            coverImg.setImageResource(R.drawable.baseline_album_24)
        }

        sheetView.findViewById<TextView>(R.id.playlist_title).text = library.name.orEmpty()
        val count = library.songs?.size ?: 0
        val countLabel = if (count == 1) "1 song" else "$count songs"
        sheetView.findViewById<TextView>(R.id.playlist_subtitle).text =
            library.sourcePlatform?.takeIf { it.isNotBlank() }?.let { "$it • $countLabel" } ?: countLabel

        val songIds = library.songs?.mapNotNull { it?.id?.takeIf { id -> id.isNotBlank() } } ?: emptyList()

        sheetView.findViewById<View>(R.id.action_play_all).setOnClickListener {
            sheet.dismiss()
            if (songIds.isNotEmpty()) {
                MusicPlayerManager.cancelAutoplay()
                MusicPlayerManager.trackQueue = ArrayList(songIds)
                MusicPlayerManager.track_position = 0
                MusicPlayerManager.MUSIC_ID = songIds[0]
                context.startActivity(
                    Intent(context, MusicOverviewActivity::class.java).putExtra("id", songIds[0])
                )
            } else {
                Toast.makeText(context, "No songs in this playlist", Toast.LENGTH_SHORT).show()
            }
        }

        sheetView.findViewById<View>(R.id.action_shuffle).setOnClickListener {
            sheet.dismiss()
            if (songIds.isNotEmpty()) {
                val shuffled = songIds.shuffled()
                MusicPlayerManager.cancelAutoplay()
                MusicPlayerManager.trackQueue = ArrayList(shuffled)
                MusicPlayerManager.track_position = 0
                MusicPlayerManager.MUSIC_ID = shuffled[0]
                context.startActivity(
                    Intent(context, MusicOverviewActivity::class.java).putExtra("id", shuffled[0])
                )
            } else {
                Toast.makeText(context, "No songs in this playlist", Toast.LENGTH_SHORT).show()
            }
        }

        sheetView.findViewById<View>(R.id.action_add_to_queue).setOnClickListener {
            sheet.dismiss()
            if (songIds.isNotEmpty()) {
                songIds.forEach { MusicPlayerManager.addToQueue(it) }
                Toast.makeText(context, "Added $countLabel to queue", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "No songs in this playlist", Toast.LENGTH_SHORT).show()
            }
        }

        val isLiked = SharedPreferenceManager.isLikedSongsLibrary(library)
        val renameBtn = sheetView.findViewById<View>(R.id.action_rename)
        val duplicateBtn = sheetView.findViewById<View>(R.id.action_duplicate)
        if (library.isCreatedByUser && !isLiked && !library.id.isNullOrBlank()) {
            renameBtn.visibility = View.VISIBLE
            duplicateBtn.visibility = View.VISIBLE
            renameBtn.setOnClickListener {
                sheet.dismiss()
                showRenameDialog(context, library, adapterPos, prefs)
            }
            duplicateBtn.setOnClickListener {
                sheet.dismiss()
                prefs.duplicateLibrary(library)
                Toast.makeText(context, "Duplicated playlist", Toast.LENGTH_SHORT).show()
                onDataChanged?.invoke()
            }
        } else {
            renameBtn.visibility = View.GONE
            duplicateBtn.visibility = View.GONE
        }

        val moveUpBtn = sheetView.findViewById<View>(R.id.action_move_up)
        val moveDownBtn = sheetView.findViewById<View>(R.id.action_move_down)
        if (allowReorder && !isLiked && data.size > 1) {
            moveUpBtn.visibility = if (adapterPos > 0) View.VISIBLE else View.GONE
            moveDownBtn.visibility = if (adapterPos < data.lastIndex) View.VISIBLE else View.GONE
            moveUpBtn.setOnClickListener {
                sheet.dismiss()
                if (adapterPos > 0) {
                    Collections.swap(data, adapterPos, adapterPos - 1)
                    notifyItemMoved(adapterPos, adapterPos - 1)
                    prefs.reorderNonLikedLibraries(data.filterNotNull())
                }
            }
            moveDownBtn.setOnClickListener {
                sheet.dismiss()
                if (adapterPos < data.lastIndex) {
                    Collections.swap(data, adapterPos, adapterPos + 1)
                    notifyItemMoved(adapterPos, adapterPos + 1)
                    prefs.reorderNonLikedLibraries(data.filterNotNull())
                }
            }
        } else {
            moveUpBtn.visibility = View.GONE
            moveDownBtn.visibility = View.GONE
        }

        val sourceCard = sheetView.findViewById<View>(R.id.imported_source_card)
        val sourceUrl = library.sourceUrl?.takeIf { it.isNotBlank() }
        if (sourceUrl != null) {
            sourceCard.visibility = View.VISIBLE
            val autoSyncSwitch = sheetView.findViewById<MaterialSwitch>(R.id.switch_auto_sync)
            autoSyncSwitch.isChecked = library.autoSync
            autoSyncSwitch.setOnCheckedChangeListener { _, isChecked ->
                val updated = library.copy(autoSync = isChecked)
                data[adapterPos] = updated
                prefs.updateLibrary(updated)
                Toast.makeText(
                    context,
                    if (isChecked) "Auto-sync enabled" else "Auto-sync disabled",
                    Toast.LENGTH_SHORT
                ).show()
            }
            sheetView.findViewById<View>(R.id.action_sync_now).setOnClickListener {
                sheet.dismiss()
                if (onSyncRequested != null) {
                    onSyncRequested.invoke(library)
                } else {
                    Toast.makeText(context, "Open Library to sync playlist", Toast.LENGTH_SHORT).show()
                }
            }
            sheetView.findViewById<View>(R.id.action_share_source).setOnClickListener {
                sheet.dismiss()
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, library.name ?: "Playlist")
                    putExtra(Intent.EXTRA_TEXT, sourceUrl)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Playlist Link"))
            }
        } else {
            sourceCard.visibility = View.GONE
        }

        val deleteCard = sheetView.findViewById<View>(R.id.delete_card)
        if (!isLiked && !library.id.isNullOrBlank()) {
            deleteCard.visibility = View.VISIBLE
            sheetView.findViewById<View>(R.id.action_delete).setOnClickListener {
                sheet.dismiss()
                MaterialAlertDialogBuilder(context)
                    .setTitle("Remove Playlist?")
                    .setMessage("Remove \"${library.name.orEmpty()}\" from your library?")
                    .setPositiveButton("Remove") { _, _ ->
                        val saved = prefs.savedLibrariesData
                        val fullIndex = saved?.lists?.indexOfFirst { it?.id == library.id } ?: -1
                        if (fullIndex >= 0) {
                            prefs.removeLibraryFromSavedLibraries(fullIndex)
                        }
                        if (adapterPos in data.indices) {
                            data.removeAt(adapterPos)
                            notifyItemRemoved(adapterPos)
                        }
                        Toast.makeText(context, "Playlist removed", Toast.LENGTH_SHORT).show()
                        onDataChanged?.invoke()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        } else {
            deleteCard.visibility = View.GONE
        }

        sheet.show()
    }

    private fun showRenameDialog(
        context: android.content.Context,
        library: Library,
        adapterPos: Int,
        prefs: SharedPreferenceManager
    ) {
        val input = EditText(context).apply {
            setText(library.name.orEmpty())
            setSelection(text.length)
            hint = "Playlist name"
            setSingleLine(true)
        }
        val pad = (20 * context.resources.displayMetrics.density).toInt()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(context)
            .setTitle("Rename Playlist")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text?.toString()?.trim().orEmpty()
                val id = library.id ?: return@setPositiveButton
                if (newName.isNotEmpty() && prefs.renameLibrary(id, newName)) {
                    data[adapterPos] = library.copy(name = newName)
                    notifyItemChanged(adapterPos)
                    Toast.makeText(context, "Renamed to \"$newName\"", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun getItemCount(): Int = data.size

    class ViewHolder(itemView: View, isBoxLayout: Boolean) : RecyclerView.ViewHolder(itemView) {
        val coverImage: ImageView? = itemView.findViewById(R.id.coverImage)
        val title: TextView = itemView.findViewById(if (isBoxLayout) R.id.albumTitle else R.id.title)
        val artist: TextView = itemView.findViewById(if (isBoxLayout) R.id.albumSubTitle else R.id.artist)
    }

    companion object {
        fun showOptionsForLibrary(
            context: android.content.Context,
            library: Library,
            onRenamed: ((String) -> Unit)? = null,
            onDeleted: (() -> Unit)? = null,
            onDuplicated: (() -> Unit)? = null
        ) {
            val prefs = SharedPreferenceManager.getInstance(context)
            val sheet = BottomSheetDialog(context, R.style.MyBottomSheetDialogTheme)
            val sheetView = LayoutInflater.from(context).inflate(R.layout.playlist_item_options_sheet, null)
            sheet.setContentView(sheetView)

            val coverUrl = library.image?.takeIf { it.isNotBlank() }
                ?: library.songs?.firstOrNull { it?.image?.isNotBlank() == true }?.image
            val coverImg = sheetView.findViewById<ImageView>(R.id.coverImage)
            if (!coverUrl.isNullOrBlank()) {
                Glide.with(coverImg)
                    .load(coverUrl)
                    .placeholder(R.drawable.baseline_album_24)
                    .error(R.drawable.baseline_album_24)
                    .into(coverImg)
            } else {
                coverImg.setImageResource(R.drawable.baseline_album_24)
            }

            sheetView.findViewById<TextView>(R.id.playlist_title).text = library.name.orEmpty()
            val count = library.songs?.size ?: 0
            val countLabel = if (count == 1) "1 song" else "$count songs"
            sheetView.findViewById<TextView>(R.id.playlist_subtitle).text =
                library.sourcePlatform?.takeIf { it.isNotBlank() }?.let { "$it • $countLabel" } ?: countLabel

            val songIds = library.songs?.mapNotNull { it?.id?.takeIf { id -> id.isNotBlank() } } ?: emptyList()

            sheetView.findViewById<View>(R.id.action_play_all).setOnClickListener {
                sheet.dismiss()
                if (songIds.isNotEmpty()) {
                    MusicPlayerManager.cancelAutoplay()
                    MusicPlayerManager.trackQueue = ArrayList(songIds)
                    MusicPlayerManager.track_position = 0
                    MusicPlayerManager.MUSIC_ID = songIds[0]
                    context.startActivity(
                        Intent(context, MusicOverviewActivity::class.java).putExtra("id", songIds[0])
                    )
                } else {
                    Toast.makeText(context, "No songs in this playlist", Toast.LENGTH_SHORT).show()
                }
            }

            sheetView.findViewById<View>(R.id.action_shuffle).setOnClickListener {
                sheet.dismiss()
                if (songIds.isNotEmpty()) {
                    val shuffled = songIds.shuffled()
                    MusicPlayerManager.cancelAutoplay()
                    MusicPlayerManager.trackQueue = ArrayList(shuffled)
                    MusicPlayerManager.track_position = 0
                    MusicPlayerManager.MUSIC_ID = shuffled[0]
                    context.startActivity(
                        Intent(context, MusicOverviewActivity::class.java).putExtra("id", shuffled[0])
                    )
                } else {
                    Toast.makeText(context, "No songs in this playlist", Toast.LENGTH_SHORT).show()
                }
            }

            sheetView.findViewById<View>(R.id.action_add_to_queue).setOnClickListener {
                sheet.dismiss()
                if (songIds.isNotEmpty()) {
                    songIds.forEach { MusicPlayerManager.addToQueue(it) }
                    Toast.makeText(context, "Added $countLabel to queue", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "No songs in this playlist", Toast.LENGTH_SHORT).show()
                }
            }

            val isLiked = SharedPreferenceManager.isLikedSongsLibrary(library)
            val renameBtn = sheetView.findViewById<View>(R.id.action_rename)
            val duplicateBtn = sheetView.findViewById<View>(R.id.action_duplicate)
            if (library.isCreatedByUser && !isLiked && !library.id.isNullOrBlank()) {
                renameBtn.visibility = View.VISIBLE
                duplicateBtn.visibility = View.VISIBLE
                renameBtn.setOnClickListener {
                    sheet.dismiss()
                    val input = EditText(context).apply {
                        setText(library.name.orEmpty())
                        setSelection(text.length)
                        hint = "Playlist name"
                        setSingleLine(true)
                    }
                    val pad = (20 * context.resources.displayMetrics.density).toInt()
                    val container = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(pad, pad / 2, pad, 0)
                        addView(input)
                    }
                    MaterialAlertDialogBuilder(context)
                        .setTitle("Rename Playlist")
                        .setView(container)
                        .setPositiveButton("Save") { _, _ ->
                            val newName = input.text?.toString()?.trim().orEmpty()
                            val id = library.id
                            if (newName.isNotEmpty() && prefs.renameLibrary(id, newName)) {
                                Toast.makeText(context, "Renamed to \"$newName\"", Toast.LENGTH_SHORT).show()
                                onRenamed?.invoke(newName)
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
                duplicateBtn.setOnClickListener {
                    sheet.dismiss()
                    prefs.duplicateLibrary(library)
                    Toast.makeText(context, "Duplicated playlist", Toast.LENGTH_SHORT).show()
                    onDuplicated?.invoke()
                }
            } else {
                renameBtn.visibility = View.GONE
                duplicateBtn.visibility = View.GONE
            }

            // Reorder rows only apply on the Library list screen.
            sheetView.findViewById<View>(R.id.action_move_up).visibility = View.GONE
            sheetView.findViewById<View>(R.id.action_move_down).visibility = View.GONE

            val sourceCard = sheetView.findViewById<View>(R.id.imported_source_card)
            val sourceUrl = library.sourceUrl?.takeIf { it.isNotBlank() }
            if (sourceUrl != null) {
                sourceCard.visibility = View.VISIBLE
                val autoSyncSwitch = sheetView.findViewById<MaterialSwitch>(R.id.switch_auto_sync)
                autoSyncSwitch.isChecked = library.autoSync
                autoSyncSwitch.setOnCheckedChangeListener { _, isChecked ->
                    val updated = library.copy(autoSync = isChecked)
                    prefs.updateLibrary(updated)
                    Toast.makeText(
                        context,
                        if (isChecked) "Auto-sync enabled" else "Auto-sync disabled",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                sheetView.findViewById<View>(R.id.action_sync_now).visibility = View.GONE
                sheetView.findViewById<View>(R.id.action_share_source).setOnClickListener {
                    sheet.dismiss()
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, library.name ?: "Playlist")
                        putExtra(Intent.EXTRA_TEXT, sourceUrl)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Playlist Link"))
                }
            } else {
                sourceCard.visibility = View.GONE
            }

            val deleteCard = sheetView.findViewById<View>(R.id.delete_card)
            if (!isLiked && !library.id.isNullOrBlank()) {
                deleteCard.visibility = View.VISIBLE
                sheetView.findViewById<View>(R.id.action_delete).setOnClickListener {
                    sheet.dismiss()
                    MaterialAlertDialogBuilder(context)
                        .setTitle("Remove Playlist?")
                        .setMessage("Remove \"${library.name.orEmpty()}\" from your library?")
                        .setPositiveButton("Remove") { _, _ ->
                            val saved = prefs.savedLibrariesData
                            val fullIndex = saved?.lists?.indexOfFirst { it?.id == library.id } ?: -1
                            if (fullIndex >= 0) {
                                prefs.removeLibraryFromSavedLibraries(fullIndex)
                            }
                            Toast.makeText(context, "Playlist removed", Toast.LENGTH_SHORT).show()
                            onDeleted?.invoke()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            } else {
                deleteCard.visibility = View.GONE
            }

            sheet.show()
        }
    }
}
