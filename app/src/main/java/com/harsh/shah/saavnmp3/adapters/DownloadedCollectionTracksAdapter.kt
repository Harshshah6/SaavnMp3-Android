package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader.DownloadedTrack

/**
 * Renders tracks belonging to an offline downloaded album or playlist using the standard
 * playlist track item layout so downloaded collections behave identically to online playlists.
 */
class DownloadedCollectionTracksAdapter(
    private val data: MutableList<DownloadedTrack>,
    private val fallbackCoverUrl: String? = null,
    private val onDeleteTrack: ((DownloadedTrack, Int) -> Unit)? = null
) : RecyclerView.Adapter<DownloadedCollectionTracksAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = View.inflate(parent.context, R.layout.activity_list_song_item, null)
        view.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        return ViewHolder(view)
    }

    override fun getItemCount(): Int = data.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val track = data[position]
        val trackId = DownloadedCollectionAdapter.playableTrackId(track)

        holder.title.text = track.title ?: "Unknown Track"
        holder.title.isSelected = true
        holder.artist.text = track.artist ?: "Unknown Artist"
        holder.artist.isSelected = true

        when {
            track.coverImage != null -> holder.coverImage.setImageBitmap(track.coverImage)
            !fallbackCoverUrl.isNullOrBlank() -> Glide.with(holder.coverImage)
                .load(fallbackCoverUrl)
                .placeholder(R.drawable.baseline_album_24)
                .error(R.drawable.baseline_album_24)
                .into(holder.coverImage)
            else -> holder.coverImage.setImageResource(R.drawable.baseline_album_24)
        }

        holder.more.setOnClickListener { anchor ->
            val popup = androidx.appcompat.widget.PopupMenu(anchor.context, anchor)
            popup.menu.add("Play Next")
            popup.menu.add("Add to Queue")
            if (onDeleteTrack != null) {
                popup.menu.add("Delete from Device")
            }
            popup.setOnMenuItemClickListener { menuItem ->
                val adapterPos = holder.bindingAdapterPosition
                if (adapterPos == RecyclerView.NO_POSITION || adapterPos >= data.size) {
                    return@setOnMenuItemClickListener false
                }
                val clickedTrack = data[adapterPos]
                val id = DownloadedCollectionAdapter.playableTrackId(clickedTrack)
                when (menuItem.title) {
                    "Play Next" -> {
                        MusicPlayerManager.playNext(id)
                        Toast.makeText(anchor.context, "Song will play next", Toast.LENGTH_SHORT).show()
                        true
                    }
                    "Add to Queue" -> {
                        MusicPlayerManager.addToQueue(id)
                        Toast.makeText(anchor.context, "Song added to queue", Toast.LENGTH_SHORT).show()
                        true
                    }
                    "Delete from Device" -> {
                        onDeleteTrack?.invoke(clickedTrack, adapterPos)
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }

        holder.itemView.setOnClickListener { view ->
            val adapterPos = holder.bindingAdapterPosition
            if (adapterPos == RecyclerView.NO_POSITION || adapterPos >= data.size) return@setOnClickListener
            val clickedTrack = data[adapterPos]
            val clickedId = DownloadedCollectionAdapter.playableTrackId(clickedTrack) ?: return@setOnClickListener

            MusicPlayerManager.cancelAutoplay()
            val queueIds = ArrayList<String?>()
            var clickedQueueIdx = 0
            for (i in data.indices) {
                val id = DownloadedCollectionAdapter.playableTrackId(data[i]) ?: continue
                if (i == adapterPos) clickedQueueIdx = queueIds.size
                queueIds.add(id)
            }
            MusicPlayerManager.trackQueue = queueIds
            MusicPlayerManager.track_position = clickedQueueIdx
            view.context.startActivity(
                Intent(view.context, MusicOverviewActivity::class.java)
                    .putExtra("id", clickedId)
            )
        }
    }

    fun removeAt(position: Int) {
        if (position in data.indices) {
            data.removeAt(position)
            notifyItemRemoved(position)
        }
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val coverImage: ImageView = itemView.findViewById(R.id.coverImage)
        val title: TextView = itemView.findViewById(R.id.title)
        val artist: TextView = itemView.findViewById(R.id.artist)
        val more: ImageView = itemView.findViewById(R.id.more)
    }
}
