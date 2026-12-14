package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader

class DownloadedCollectionAdapter(
    private val data: List<TrackDownloader.DownloadedCollection>,
    private val onOpen: (TrackDownloader.DownloadedCollection) -> Unit,
    private val onDelete: ((TrackDownloader.DownloadedCollection) -> Unit)? = null
) : RecyclerView.Adapter<DownloadedCollectionAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = View.inflate(parent.context, R.layout.downloaded_collection_item, null)
        view.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val collection = data[position]
        val context = holder.itemView.context

        holder.title.text = collection.title
        holder.title.isSelected = true
        holder.subtitle.text = buildString {
            append(collection.typeLabel)
            append(" • ")
            append(collection.songCount)
            append(if (collection.songCount == 1) " song" else " songs")
            append(" • Downloaded")
        }

        when {
            collection.coverImage != null -> holder.cover.setImageBitmap(collection.coverImage)
            !collection.coverUrl.isNullOrBlank() -> Glide.with(holder.cover)
                .load(collection.coverUrl)
                .placeholder(R.drawable.baseline_album_24)
                .error(R.drawable.baseline_album_24)
                .into(holder.cover)
            else -> holder.cover.setImageResource(R.drawable.baseline_album_24)
        }

        holder.itemView.setOnClickListener { onOpen(collection) }

        holder.more.setOnClickListener { anchor ->
            val popup = androidx.appcompat.widget.PopupMenu(context, anchor)
            popup.menu.add("Open")
            popup.menu.add("Play All")
            if (onDelete != null) popup.menu.add("Delete Download")
            popup.setOnMenuItemClickListener { item ->
                when (item.title) {
                    "Open" -> {
                        onOpen(collection)
                        true
                    }
                    "Play All" -> {
                        playCollection(context, collection)
                        true
                    }
                    "Delete Download" -> {
                        onDelete?.invoke(collection)
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }
    }

    private fun playCollection(
        context: android.content.Context,
        collection: TrackDownloader.DownloadedCollection
    ) {
        playTracks(context, collection.songs, "No playable songs in this collection")
    }

    override fun getItemCount(): Int = data.size

    companion object {
        /** Starts playback of all downloaded [tracks] while preserving the full up-next queue. */
        fun playTracks(
            context: android.content.Context,
            tracks: List<TrackDownloader.DownloadedTrack>,
            emptyMessage: String = "No downloaded tracks available"
        ) {
            val ids = tracks.mapNotNull {
                it.trackUID?.takeIf { uid -> uid.isNotBlank() }
                    ?: it.title?.takeIf { title -> title.isNotBlank() }
            }
            if (ids.isEmpty()) {
                Toast.makeText(context, emptyMessage, Toast.LENGTH_SHORT).show()
                return
            }
            MusicPlayerManager.cancelAutoplay()
            MusicPlayerManager.trackQueue = ArrayList(ids)
            MusicPlayerManager.track_position = 0
            context.startActivity(
                Intent(context, MusicOverviewActivity::class.java)
                    .putExtra("id", ids[0])
            )
        }
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val cover: ImageView = itemView.findViewById(R.id.coverImage)
        val title: TextView = itemView.findViewById(R.id.title)
        val subtitle: TextView = itemView.findViewById(R.id.subtitle)
        val more: ImageView = itemView.findViewById(R.id.more)
    }
}
