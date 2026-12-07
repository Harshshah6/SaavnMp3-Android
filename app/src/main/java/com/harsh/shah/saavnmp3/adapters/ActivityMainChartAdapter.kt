package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.ListActivity
import com.harsh.shah.saavnmp3.model.AlbumItem

/**
 * Horizontal list for editorial charts. Charts are playlists, so tapping one
 * opens ListActivity without the album type flag.
 */
class ActivityMainChartAdapter(private val data: MutableList<AlbumItem?>) :
    RecyclerView.Adapter<ActivityMainChartAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = View.inflate(
            parent.context,
            if (viewType == 0) R.layout.activity_main_songs_item else R.layout.songs_item_shimmer,
            null
        )
        view.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (getItemViewType(position) == 1) {
            (holder.itemView.findViewById<View?>(R.id.shimmer) as ShimmerFrameLayout).startShimmer()
            return
        }

        val item = data[position] ?: return
        (holder.itemView.findViewById<View?>(R.id.albumTitle) as TextView).text = item.albumTitle()
        (holder.itemView.findViewById<View?>(R.id.albumSubTitle) as TextView).text = item.albumSubTitle()

        holder.itemView.findViewById<View>(R.id.albumTitle).isSelected = true
        holder.itemView.findViewById<View>(R.id.albumSubTitle).isSelected = true

        val coverImage = holder.itemView.findViewById<ImageView?>(R.id.coverImage)
        if (!item.albumCover.isNullOrEmpty()) {
            Glide.with(coverImage!!)
                .load(item.albumCover)
                .placeholder(R.drawable.baseline_album_24)
                .error(R.drawable.baseline_album_24)
                .into(coverImage)
        } else {
            coverImage?.setImageResource(R.drawable.baseline_album_24)
        }

        holder.itemView.setOnClickListener { view ->
            view.context.startActivity(
                Intent(view.context, ListActivity::class.java)
                    .putExtra("data", Gson().toJson(item))
                    .putExtra("id", item.id)
            )
        }
    }

    override fun getItemCount(): Int = data.size

    override fun getItemViewType(position: Int): Int {
        return if (data[position]?.albumTitle() == "<shimmer>") 1 else 0
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
}
