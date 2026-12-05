package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.facebook.shimmer.ShimmerFrameLayout
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.bumptech.glide.Glide
import androidx.core.net.toUri


class ActivityMainPopularSongs(private val data: MutableList<AlbumItem?>) :
    RecyclerView.Adapter<ActivityMainPopularSongs.ViewHolder?>() {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val _v = View.inflate(
            parent.context,
            if (viewType == 0) R.layout.activity_main_songs_item else R.layout.songs_item_shimmer,
            null
        )
        _v.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        return ViewHolder(_v)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (getItemViewType(position) == 1) {
            (holder.itemView.findViewById<View?>(R.id.shimmer) as ShimmerFrameLayout).startShimmer()
            return
        }

        (holder.itemView.findViewById<View?>(R.id.albumTitle) as TextView).text = data[position]!!.albumTitle()
        (holder.itemView.findViewById<View?>(R.id.albumSubTitle) as TextView).text = data[position]!!.albumSubTitle()

        holder.itemView.findViewById<View>(R.id.albumTitle).isSelected = true
        holder.itemView.findViewById<View>(R.id.albumSubTitle).isSelected = true

        if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(holder.itemView.context)) {
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvFocusScale(holder.itemView)
        }

        val coverImage = holder.itemView.findViewById<ImageView?>(R.id.coverImage)
        val coverUrl = data[position]?.albumCover
        if (coverImage != null) {
            if (!coverUrl.isNullOrEmpty()) {
                Glide.with(coverImage)
                    .load(coverUrl)
                    .placeholder(R.drawable.baseline_album_24)
                    .error(R.drawable.baseline_album_24)
                    .into(coverImage)
            } else {
                coverImage.setImageResource(R.drawable.baseline_album_24)
            }
        }

        holder.itemView.setOnClickListener { v: View? ->
            MusicPlayerManager.cancelAutoplay()
            MusicPlayerManager.trackQueue?.clear()
            val songId = data[position]?.id ?: return@setOnClickListener
            for (i in data.indices) {
                val item = data[i]
                if (item != null && item.id != null && item.albumTitle() != "<shimmer>") {
                    MusicPlayerManager.trackQueue?.add(item.id)
                }
            }
            MusicPlayerManager.track_position = position
            v!!.context.startActivity(
                Intent(v.context, MusicOverviewActivity::class.java).putExtra(
                    "id",
                    songId
                )
            )
        }
    }

    override fun getItemCount(): Int {
        return data.size
    }

    override fun getItemViewType(position: Int): Int {
        return if (data[position]!!.albumTitle() == "<shimmer>") 1 else 0
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
}
