package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.ArtistProfileActivity
import com.harsh.shah.saavnmp3.activities.ListActivity
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.model.BasicDataRecord
import com.harsh.shah.saavnmp3.model.SearchListItem
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.bumptech.glide.Glide
import androidx.core.net.toUri

class ActivitySearchListItemAdapter(val data: MutableList<SearchListItem>) :
    RecyclerView.Adapter<ActivitySearchListItemAdapter.ViewHolder?>() {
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

        holder.itemView.findViewById<View>(R.id.title).isSelected = true
        holder.itemView.findViewById<View>(R.id.artist).isSelected = true

        val item = data[position]

        (holder.itemView.findViewById<View?>(R.id.title) as TextView).text = item.title()
        
        val typePrefix = when (item.type) {
            SearchListItem.Type.SONG -> "Song"
            SearchListItem.Type.ALBUM -> "Album"
            SearchListItem.Type.PLAYLIST -> "Playlist"
            SearchListItem.Type.ARTIST -> "Artist"
            else -> ""
        }
        val rawSubtitle = item.subtitle()?.trim().orEmpty()
        val formattedSubtitle = when {
            typePrefix.isNotEmpty() && rawSubtitle.isNotEmpty() && !rawSubtitle.equals(typePrefix, ignoreCase = true) ->
                "$typePrefix • $rawSubtitle"
            typePrefix.isNotEmpty() -> typePrefix
            else -> rawSubtitle
        }
        (holder.itemView.findViewById<View?>(R.id.artist) as TextView).text = formattedSubtitle

        val coverCard = holder.itemView.findViewById<com.google.android.material.card.MaterialCardView>(R.id.coverCard)
        if (coverCard != null) {
            val radiusRes = if (item.type == SearchListItem.Type.ARTIST) {
                com.intuit.sdp.R.dimen._20sdp
            } else {
                com.intuit.sdp.R.dimen._4sdp
            }
            coverCard.radius = coverCard.context.resources.getDimension(radiusRes)
        }

        val moreIcon = holder.itemView.findViewById<ImageView>(R.id.more)
        if (item.type == SearchListItem.Type.SONG && !item.id.isNullOrBlank()) {
            moreIcon.visibility = View.VISIBLE
            moreIcon.setOnClickListener { v ->
                val adapterPos = holder.bindingAdapterPosition
                val clickedItem = data.getOrNull(adapterPos) ?: return@setOnClickListener
                com.harsh.shah.saavnmp3.utils.SongActionsSheetHelper.show(
                    context = v.context,
                    songId = clickedItem.id,
                    title = clickedItem.title(),
                    subtitle = clickedItem.subtitle(),
                    imageUrl = clickedItem.coverImage
                )
            }
        } else {
            moreIcon.visibility = View.GONE
            moreIcon.setOnClickListener(null)
        }

        val coverView = holder.itemView.findViewById<ImageView?>(R.id.coverImage)
        if (coverView != null) {
            if (!item.coverImage.isNullOrEmpty()) {
                Glide.with(holder.itemView)
                    .load(item.coverImage)
                    .placeholder(R.drawable.baseline_album_24)
                    .error(R.drawable.baseline_album_24)
                    .into(coverView)
            } else {
                coverView.setImageResource(R.drawable.baseline_album_24)
            }
        }

        holder.itemView.setOnClickListener {
            val intent = Intent()
            intent.putExtra("id", item.id)
            when (item.type) {
                SearchListItem.Type.SONG -> {
                    MusicPlayerManager.cancelAutoplay()
                    MusicPlayerManager.trackQueue?.clear()
                    var clickIndex = 0
                    var validIndex = 0
                    val adapterPos = holder.bindingAdapterPosition
                    for (i in data.indices) {
                        val searchItem = data[i]
                        if (searchItem.type == SearchListItem.Type.SONG && !searchItem.id.isNullOrEmpty() && searchItem.id != "<shimmer>") {
                            MusicPlayerManager.trackQueue?.add(searchItem.id)
                            if (i == adapterPos) {
                                clickIndex = validIndex
                            }
                            validIndex++
                        }
                    }
                    MusicPlayerManager.track_position = clickIndex
                    intent.setClass(holder.itemView.context, MusicOverviewActivity::class.java)
                }

                SearchListItem.Type.ALBUM -> {
                    val albumItem =
                        AlbumItem(item.title(), item.subtitle(), item.coverImage, item.id)
                    intent.putExtra("data", Gson().toJson(albumItem))
                    intent.putExtra("type", "album")
                    intent.setClass(holder.itemView.context, ListActivity::class.java)
                }

                SearchListItem.Type.PLAYLIST -> {
                    val albumItem =
                        AlbumItem(item.title(), item.subtitle(), item.coverImage, item.id)
                    intent.putExtra("data", Gson().toJson(albumItem))
                    intent.setClass(holder.itemView.context, ListActivity::class.java)
                }

                SearchListItem.Type.ARTIST -> {
                    intent.setClass(holder.itemView.context, ArtistProfileActivity::class.java)
                    intent.putExtra(
                        "data",
                        Gson().toJson(BasicDataRecord(item.id, item.title(), "", item.coverImage))
                    )
                }

                else -> {}
            }
            holder.itemView.context.startActivity(intent)
        }
    }

    override fun getItemCount(): Int {
        return data.size
    }

    override fun getItemViewType(position: Int): Int {
        return if (data[position].id == "<shimmer>") 1 else 0
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
}
