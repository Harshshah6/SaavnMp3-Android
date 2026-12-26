package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.ListActivity
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries.Library
import com.bumptech.glide.Glide
import androidx.core.net.toUri
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import android.widget.Toast

class SavedLibrariesAdapter(
    private val data: MutableList<Library?>,
    private val isBoxLayout: Boolean = false
) : RecyclerView.Adapter<SavedLibrariesAdapter.ViewHolder>() {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val layoutRes = if (isBoxLayout) R.layout.activity_main_songs_item else R.layout.activity_list_song_item
        val _v = View.inflate(parent.context, layoutRes, null)
        _v.layoutParams = if (isBoxLayout) {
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
        return ViewHolder(_v, isBoxLayout)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val library = data[position]!!
        holder.title.text = library.name
        holder.artist.text = library.description
        holder.title.isSelected = true
        holder.artist.isSelected = true

        if (isBoxLayout && com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(holder.itemView.context)) {
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvFocusScale(holder.itemView)
        }

        // Use first song's image if library cover is blank
        val coverUrl = library.image?.takeIf { it.isNotBlank() }
            ?: library.songs?.firstOrNull { it?.image?.isNotBlank() == true }?.image
        if (!coverUrl.isNullOrBlank()) {
            Glide.with(holder.coverImage!!)
                .load(coverUrl)
                .placeholder(R.drawable.baseline_album_24)
                .error(R.drawable.baseline_album_24)
                .into(holder.coverImage!!)
        } else {
            holder.coverImage?.setImageResource(R.drawable.baseline_album_24)
        }

        val openPlaylist: (android.content.Context) -> Unit = { ctx ->
            val albumItem = AlbumItem(
                library.name,
                library.description,
                coverUrl,
                library.id
            )
            if (library.isCreatedByUser) {
                ctx.startActivity(
                    Intent(ctx, ListActivity::class.java)
                        .putExtra("id", library.id)
                        .putExtra("data", Gson().toJson(albumItem))
                        .putExtra("type", "playlist")
                        .putExtra("createdByUser", true)
                )
            } else {
                ctx.startActivity(
                    Intent(ctx, ListActivity::class.java)
                        .putExtra("data", Gson().toJson(albumItem))
                        .putExtra("type", if (library.isAlbum) "album" else "playlist")
                        .putExtra("id", library.id)
                )
            }
        }

        val showActions: (android.content.Context) -> Unit = { ctx ->
            val songIds = library.songs?.mapNotNull { it?.id } ?: emptyList()
            val actions = mutableListOf(
                com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.ActionItem(
                    "Play All",
                    R.drawable.play_arrow_24px
                ) {
                    if (songIds.isNotEmpty()) {
                        MusicPlayerManager.cancelAutoplay()
                        MusicPlayerManager.trackQueue = ArrayList(songIds)
                        MusicPlayerManager.track_position = 0
                        MusicPlayerManager.MUSIC_ID = songIds[0]
                        ctx.startActivity(
                            Intent(ctx, com.harsh.shah.saavnmp3.activities.MusicOverviewActivity::class.java)
                                .putExtra("id", songIds[0])
                        )
                    } else {
                        Toast.makeText(ctx, "No songs in this playlist", Toast.LENGTH_SHORT).show()
                    }
                },
                com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.ActionItem(
                    "Shuffle",
                    R.drawable.shuffle_24px
                ) {
                    if (songIds.isNotEmpty()) {
                        val shuffled = songIds.shuffled()
                        MusicPlayerManager.cancelAutoplay()
                        MusicPlayerManager.trackQueue = ArrayList(shuffled)
                        MusicPlayerManager.track_position = 0
                        MusicPlayerManager.MUSIC_ID = shuffled[0]
                        ctx.startActivity(
                            Intent(ctx, com.harsh.shah.saavnmp3.activities.MusicOverviewActivity::class.java)
                                .putExtra("id", shuffled[0])
                        )
                    } else {
                        Toast.makeText(ctx, "No songs in this playlist", Toast.LENGTH_SHORT).show()
                    }
                },
                com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.ActionItem(
                    "Play Next",
                    R.drawable.ic_queue_music
                ) {
                    if (songIds.isNotEmpty()) {
                        val q = MusicPlayerManager.trackQueue ?: ArrayList<String?>().also { MusicPlayerManager.trackQueue = it }
                        val insertAt = if (q.isEmpty()) 0 else (MusicPlayerManager.track_position + 1).coerceIn(0, q.size)
                        q.addAll(insertAt, songIds)
                        Toast.makeText(ctx, "Playing ${songIds.size} tracks next", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(ctx, "No songs in this playlist", Toast.LENGTH_SHORT).show()
                    }
                },
                com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.ActionItem(
                    "Add to Queue",
                    R.drawable.ic_queue_music
                ) {
                    if (songIds.isNotEmpty()) {
                        val q = MusicPlayerManager.trackQueue ?: ArrayList<String?>().also { MusicPlayerManager.trackQueue = it }
                        q.addAll(songIds)
                        Toast.makeText(ctx, "Added ${songIds.size} tracks to queue", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(ctx, "No songs in this playlist", Toast.LENGTH_SHORT).show()
                    }
                },
                com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.ActionItem(
                    "View Playlist",
                    R.drawable.baseline_library_music_24
                ) {
                    openPlaylist(ctx)
                },
                com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.ActionItem(
                    "Share",
                    R.drawable.share_24px
                ) {
                    val shareText = buildString {
                        append(library.name ?: "Playlist")
                        if (!library.description.isNullOrBlank()) append("\n${library.description}")
                        val tracks = library.songs?.mapNotNull { it?.title }?.take(10).orEmpty()
                        if (tracks.isNotEmpty()) {
                            append("\n\nTracks:\n")
                            tracks.forEachIndexed { idx, t -> append("${idx + 1}. $t\n") }
                        }
                    }
                    ctx.startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            },
                            "Share Playlist"
                        )
                    )
                }
            )
            val isLiked = com.harsh.shah.saavnmp3.utils.SharedPreferenceManager.isLikedSongsLibrary(library)
            if (!isLiked) {
                actions.add(
                    com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.ActionItem(
                        "Remove Playlist",
                        R.drawable.ic_delete_24,
                        isDestructive = true
                    ) {
                        com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
                            .setTitle("Remove Playlist")
                            .setMessage("Remove \"${library.name ?: "Playlist"}\" from your library?")
                            .setPositiveButton("Remove") { _, _ ->
                                val spm = com.harsh.shah.saavnmp3.utils.SharedPreferenceManager.getInstance(ctx)
                                val savedData = spm.savedLibrariesData
                                savedData?.lists?.removeAll { it?.id == library.id }
                                spm.savedLibrariesData = savedData
                                val adapterPos = holder.bindingAdapterPosition
                                if (adapterPos in data.indices) {
                                    data.removeAt(adapterPos)
                                    notifyItemRemoved(adapterPos)
                                }
                                Toast.makeText(ctx, "Removed \"${library.name}\"", Toast.LENGTH_SHORT).show()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                )
            }
            com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.show(
                context = ctx,
                title = library.name ?: "Playlist",
                subtitle = library.description,
                items = actions
            )
        }

        // 3-dots more menu sheet
        val moreIcon = holder.itemView.findViewById<ImageView>(R.id.more)
        moreIcon?.setOnClickListener { v -> showActions(v.context) }
        holder.itemView.setOnLongClickListener { v ->
            showActions(v.context)
            true
        }

        holder.itemView.setOnClickListener { v -> openPlaylist(v.context) }
    }

    override fun getItemCount(): Int {
        return data.size
    }

    class ViewHolder(itemView: View, isBoxLayout: Boolean) : RecyclerView.ViewHolder(itemView) {
        val coverImage: ImageView? = itemView.findViewById(R.id.coverImage)
        val title: TextView = itemView.findViewById(if (isBoxLayout) R.id.albumTitle else R.id.title)
        val artist: TextView = itemView.findViewById(if (isBoxLayout) R.id.albumSubTitle else R.id.artist)
    }
}
