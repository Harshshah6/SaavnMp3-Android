package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.facebook.shimmer.ShimmerFrameLayout
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.databinding.ActivityArtistProfileViewTopSongsItemBinding
import com.harsh.shah.saavnmp3.records.SongResponse.Song
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SongActionsSheetHelper
import com.bumptech.glide.Glide
import androidx.core.net.toUri
import android.widget.Toast

class ActivityArtistProfileTopSongsAdapter(private val data: MutableList<Song?>) :
    RecyclerView.Adapter<ActivityArtistProfileTopSongsAdapter.ViewHolder?>() {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val v = android.view.LayoutInflater.from(parent.context).inflate(
            if (viewType == 1) R.layout.activity_artist_profile_view_top_songs_item else R.layout.artist_profile_view_top_songs_shimmer,
            parent,
            false
        )
        return ViewHolder(v)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (getItemViewType(position) == 0) {
            (holder.itemView.findViewById<View?>(R.id.shimmer) as ShimmerFrameLayout).startShimmer()
            return
        }

        val itemView = ActivityArtistProfileViewTopSongsItemBinding.bind(holder.itemView)

        itemView.position.text = (position + 1).toString()
        itemView.coverTitle.text = data.get(position)!!.name()
        itemView.coverPlayed.text = String.format("%s | %s", data[position]!!.year, data[position]!!.label)
        SongActionsSheetHelper.bindPlayingIndicator(
            titleView = itemView.coverTitle,
            scrimView = null,
            indicatorView = null,
            songId = data[position]?.id
        )
        val images = data[position]?.image
        val url = if (images.isNullOrEmpty()) "" else images[images.size - 1]?.url ?: ""
        if (url.isNotEmpty()) {
            Glide.with(itemView.coverImage)
                .load(url)
                .placeholder(R.drawable.baseline_album_24)
                .error(R.drawable.baseline_album_24)
                .into(itemView.coverImage)
        } else {
            itemView.coverImage.setImageResource(R.drawable.baseline_album_24)
        }

        holder.itemView.setOnLongClickListener { v ->
            val adapterPos = holder.bindingAdapterPosition
            val song = data.getOrNull(adapterPos) ?: return@setOnLongClickListener false
            val songImages = song.image
            val imgUrl = if (songImages.isNullOrEmpty()) "" else songImages[songImages.size - 1]?.url ?: ""
            SongActionsSheetHelper.show(
                context = v.context,
                songId = song.id,
                title = song.name(),
                subtitle = String.format("%s | %s", song.year, song.label),
                imageUrl = imgUrl
            )
            true
        }

        holder.itemView.setOnClickListener { view: View? ->
            MusicPlayerManager.cancelAutoplay()
            MusicPlayerManager.trackQueue?.clear()
            val songId = data[position]?.id
            var clickIndex = position
            var validIndex = 0
            for (i in data.indices) {
                val song = data[i]
                if (song != null && song.id != null && song.id != "<shimmer>") {
                    MusicPlayerManager.trackQueue?.add(song.id)
                    if (i == position) {
                        clickIndex = validIndex
                    }
                    validIndex++
                }
            }
            MusicPlayerManager.track_position = clickIndex
            view!!.context.startActivity(
                Intent(
                    view.context,
                    MusicOverviewActivity::class.java
                ).putExtra("id", data[position]!!.id)
            )
        }
    }

    override fun getItemCount(): Int {
        return data.size
    }

    override fun getItemViewType(position: Int): Int {
        if (data.get(position)!!.id == "<shimmer>") return 0
        else return 1
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
}
