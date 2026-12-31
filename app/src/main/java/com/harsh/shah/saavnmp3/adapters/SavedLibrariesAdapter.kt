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
        com.harsh.shah.saavnmp3.utils.MotionHelper.applyPressScale(holder.itemView, 0.96f)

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

        // 3-dots more menu
        val moreIcon = holder.itemView.findViewById<ImageView>(R.id.more)
        moreIcon?.setOnClickListener { v ->
            val popup = androidx.appcompat.widget.PopupMenu(v.context, v)
            popup.menu.add("Play All")
            popup.setOnMenuItemClickListener { menuItem ->
                when (menuItem.title) {
                    "Play All" -> {
                        val songIds = library.songs?.mapNotNull { it?.id } ?: emptyList()
                        if (songIds.isNotEmpty()) {
                            MusicPlayerManager.cancelAutoplay()
                            MusicPlayerManager.trackQueue = ArrayList(songIds)
                            MusicPlayerManager.track_position = 0
                            MusicPlayerManager.MUSIC_ID = songIds[0]
                            val intent = Intent(v.context, com.harsh.shah.saavnmp3.activities.MusicOverviewActivity::class.java)
                                .putExtra("id", songIds[0])
                            v.context.startActivity(intent)
                        } else {
                            Toast.makeText(v.context, "No songs in this library", Toast.LENGTH_SHORT).show()
                        }
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }

        holder.itemView.setOnClickListener(View.OnClickListener { v: View? ->
            val albumItem = AlbumItem(
                library.name,
                library.description,
                coverUrl,
                library.id
            )
            if (library.isCreatedByUser) {
                v!!.context.startActivity(
                    Intent(v.context, ListActivity::class.java)
                        .putExtra("id", library.id)
                        .putExtra("data", Gson().toJson(albumItem))
                        .putExtra("type", "playlist")
                        .putExtra("createdByUser", true)
                )
                return@OnClickListener
            }
            v!!.context.startActivity(
                Intent(v.context, ListActivity::class.java)
                    .putExtra("data", Gson().toJson(albumItem))
                    .putExtra("type", if (library.isAlbum) "album" else "playlist")
                    .putExtra("id", library.id)
            )
        })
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
