package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.databinding.ActivityListSongItemBinding
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries.Library
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.bumptech.glide.Glide
import androidx.core.net.toUri

class UserCreatedSongsListAdapter(
    private val data: MutableList<Library.Songs?>,
    private val onRemoveSong: ((position: Int, song: Library.Songs) -> Unit)? = null
) :
    RecyclerView.Adapter<UserCreatedSongsListAdapter.ViewHolder?>() {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val _v = View.inflate(parent.context, R.layout.activity_list_song_item, null)
        _v.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        return ViewHolder(_v)
    }

    override fun getItemCount(): Int {
        return data.size
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.binding.title.text = data[position]!!.title
        holder.binding.artist.text = data[position]!!.description
        val imageUrl = data[position]?.image
        if (imageUrl?.isNotBlank() == true) {
            Glide.with(holder.binding.coverImage)
                .load(imageUrl)
                .placeholder(R.drawable.baseline_album_24)
                .error(R.drawable.baseline_album_24)
                .into(holder.binding.coverImage)
        } else {
            holder.binding.coverImage.setImageResource(R.drawable.baseline_album_24)
        }

        com.harsh.shah.saavnmp3.utils.SongActionsSheetHelper.bindPlayingIndicator(
            titleView = holder.binding.title,
            scrimView = holder.binding.playingScrim,
            indicatorView = holder.binding.playingIndicator,
            songId = data.getOrNull(position)?.id
        )

        // Wire up the 3-dots action sheet
        val moreIcon = holder.itemView.findViewById<ImageView>(R.id.more)
        moreIcon?.setOnClickListener { v ->
            val adapterPos = holder.bindingAdapterPosition
            if (adapterPos == RecyclerView.NO_POSITION) return@setOnClickListener
            val targetSong = data.getOrNull(adapterPos) ?: return@setOnClickListener
            val removeCallback: (() -> Unit)? = onRemoveSong?.let { callback ->
                {
                    val removePos = holder.bindingAdapterPosition
                    if (removePos != RecyclerView.NO_POSITION && removePos in data.indices) {
                        data.removeAt(removePos)
                        notifyItemRemoved(removePos)
                        notifyItemRangeChanged(removePos, data.size - removePos)
                        callback.invoke(removePos, targetSong)
                    }
                }
            }
            com.harsh.shah.saavnmp3.utils.SongActionsSheetHelper.show(
                context = v.context,
                songId = targetSong.id,
                title = targetSong.title.orEmpty(),
                subtitle = targetSong.description.orEmpty(),
                imageUrl = targetSong.image,
                onRemoveFromPlaylist = removeCallback
            )
        }

        holder.itemView.setOnClickListener { view: View? ->
            // Build full queue from list and set correct position
            MusicPlayerManager.cancelAutoplay()
            MusicPlayerManager.trackQueue?.clear()
            var clickIndex = 0
            var validIndex = 0
            for (i in data.indices) {
                val song = data[i]
                if (song != null && !song.id.isNullOrEmpty()) {
                    MusicPlayerManager.trackQueue?.add(song.id)
                    if (i == position) clickIndex = validIndex
                    validIndex++
                }
            }
            MusicPlayerManager.track_position = clickIndex
            holder.itemView.context.startActivity(
                Intent(view!!.context, MusicOverviewActivity::class.java)
                    .putExtra("id", data[position]!!.id)
            )
        }
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var binding: ActivityListSongItemBinding = ActivityListSongItemBinding.bind(itemView)
    }
}
