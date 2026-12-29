package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.ListActivity
import com.harsh.shah.saavnmp3.databinding.ActivityArtistProfileViewTopSongsItemBinding
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.records.AlbumsSearch
import com.bumptech.glide.Glide
import androidx.core.net.toUri

class ActivityArtistProfileTopAlbumsAdapter(private val data: MutableList<AlbumsSearch.Data.Results?>) :
    RecyclerView.Adapter<ActivityArtistProfileTopAlbumsAdapter.ViewHolder?>() {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val _v = View.inflate(
            parent.context,
            if (viewType == 1) R.layout.activity_artist_profile_view_top_songs_item else R.layout.artist_profile_view_top_songs_shimmer,
            null
        )
        _v.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        return ViewHolder(_v)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (getItemViewType(position) == 0) {
            (holder.itemView.findViewById<View?>(R.id.shimmer) as ShimmerFrameLayout).startShimmer()
            return
        }

        val itemView = ActivityArtistProfileViewTopSongsItemBinding.bind(holder.itemView)

        itemView.position.text = (position + 1).toString()
        itemView.coverTitle.text = data[position]!!.name()
        itemView.coverPlayed.text = String.format("%s | %s", data[position]!!.year, data[position]!!.language)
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

        itemView.more.setOnClickListener { v ->
            val album = data[position] ?: return@setOnClickListener
            val popup = androidx.appcompat.widget.PopupMenu(v.context, v)
            popup.menu.add("Open Album")
            popup.menu.add("Share")
            popup.setOnMenuItemClickListener { menuItem ->
                when (menuItem.title) {
                    "Open Album" -> {
                        val itemImages = album.image
                        val itemUrl = if (itemImages.isNullOrEmpty()) "" else itemImages[itemImages.size - 1]?.url ?: ""
                        val albumItem = AlbumItem(album.id, album.name(), itemUrl, album.id)
                        v.context.startActivity(
                            Intent(v.context, ListActivity::class.java)
                                .putExtra("data", Gson().toJson(albumItem))
                                .putExtra("type", "album")
                                .putExtra("id", album.id)
                        )
                        true
                    }
                    "Share" -> {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "${album.name()} - ${album.url ?: ""}".trim())
                        }
                        v.context.startActivity(Intent.createChooser(shareIntent, "Share Album"))
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }

        holder.itemView.setOnClickListener(View.OnClickListener {
            val item = data[position] ?: return@OnClickListener
            val itemImages = item.image
            val itemUrl = if (itemImages.isNullOrEmpty()) "" else itemImages[itemImages.size - 1]?.url ?: ""
            val albumItem = AlbumItem(
                item.id,
                item.name(),
                itemUrl,
                item.id
            )
            holder.itemView.context.startActivity(
                Intent(holder.itemView.context, ListActivity::class.java)
                    .putExtra("data", Gson().toJson(albumItem))
                    .putExtra("type", "album")
                    .putExtra("id", data[position]!!.id)
            )
        })
    }

    override fun getItemCount(): Int {
        return data.size
    }

    override fun getItemViewType(position: Int): Int {
        return if (data[position]!!.id == "<shimmer>") 0 else 1
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
}
