package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.facebook.shimmer.ShimmerFrameLayout
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.records.SongResponse.Song
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.bumptech.glide.Glide
import androidx.core.net.toUri
import android.widget.Toast


class ActivityListSongsItemAdapter(
    private val data: MutableList<Song>,
    private val fallbackCoverUrl: String? = null
) :
    RecyclerView.Adapter<ActivityListSongsItemAdapter.ViewHolder?>() {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val _v = View.inflate(
            parent.context,
            if (viewType == 0) R.layout.activity_list_song_item else R.layout.activity_list_shimmer,
            null
        )
        val layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        _v.layoutParams = layoutParams
        return ViewHolder(_v)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (getItemViewType(position) == 1) {
            (holder.itemView.findViewById<View?>(R.id.shimmer) as ShimmerFrameLayout).startShimmer()
            return
        }

        val song = data[position]

        holder.titleView?.isSelected = true
        holder.artistView?.isSelected = true
        holder.titleView?.text = song.name()

        val artistsList = song.artists?.all ?: emptyList()
        val artistNames = artistsList.mapNotNull { it?.name() }.distinct().joinToString(", ")
        holder.artistView?.text = artistNames

        val images = song.image
        val imgUrl = if (!images.isNullOrEmpty()) images[images.size - 1]?.url ?: ""
                     else fallbackCoverUrl ?: ""
        val coverView = holder.coverView
        if (coverView != null) {
            if (imgUrl.isNotEmpty()) {
                Glide.with(holder.itemView)
                    .load(imgUrl)
                    .placeholder(R.drawable.baseline_album_24)
                    .error(R.drawable.baseline_album_24)
                    .into(coverView)
            } else {
                coverView.setImageResource(R.drawable.baseline_album_24)
            }
        }

        com.harsh.shah.saavnmp3.utils.SongActionsSheetHelper.bindPlayingIndicator(
            titleView = holder.titleView,
            scrimView = holder.playingScrim,
            indicatorView = holder.playingIndicator,
            songId = song.id
        )

        holder.moreIcon?.setOnClickListener { v ->
            val adapterPos = holder.bindingAdapterPosition
            val clickedSong = data.getOrNull(adapterPos) ?: return@setOnClickListener
            val images = clickedSong.image
            val songImage = if (!images.isNullOrEmpty()) {
                images[images.size - 1]?.url.orEmpty()
            } else {
                fallbackCoverUrl.orEmpty()
            }
            val artistNames = clickedSong.artists?.primary
                ?.mapNotNull { it?.name()?.takeIf { n -> n.isNotBlank() } }
                ?.joinToString(", ")
                ?.takeIf { it.isNotBlank() }
                ?: clickedSong.label.orEmpty()
            com.harsh.shah.saavnmp3.utils.SongActionsSheetHelper.show(
                context = v.context,
                songId = clickedSong.id,
                title = clickedSong.name(),
                subtitle = artistNames,
                imageUrl = songImage
            )
        }

        holder.itemView.setOnClickListener { view: View? ->
            MusicPlayerManager.cancelAutoplay()
            MusicPlayerManager.trackQueue?.clear()
            var clickIndex = 0
            var validIndex = 0
            val adapterPos = holder.bindingAdapterPosition
            for (i in data.indices) {
                val id = data[i].id
                if (id != null && id != "<shimmer>") {
                    MusicPlayerManager.trackQueue?.add(id)
                    if (i == adapterPos) {
                        clickIndex = validIndex
                    }
                    validIndex++
                }
            }
            MusicPlayerManager.track_position = clickIndex
            holder.itemView.context.startActivity(
                Intent(view!!.context, MusicOverviewActivity::class.java).putExtra(
                    "id",
                    song.id
                )
            )
        }
    }

    override fun getItemCount(): Int {
        return data.size
    }

    override fun getItemViewType(position: Int): Int {
        return if (data[position].id == "<shimmer>") 1 else 0
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val titleView: TextView? = itemView.findViewById(R.id.title)
        val artistView: TextView? = itemView.findViewById(R.id.artist)
        val coverView: ImageView? = itemView.findViewById(R.id.coverImage)
        val moreIcon: ImageView? = itemView.findViewById(R.id.more)
        val playingScrim: View? = itemView.findViewById(R.id.playing_scrim)
        val playingIndicator: com.harsh.shah.saavnmp3.utils.customview.PlayingIndicatorView? =
            itemView.findViewById(R.id.playing_indicator)
    }
}
