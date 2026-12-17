package com.harsh.shah.saavnmp3.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.utils.attachSnapHelper
import me.everything.android.ui.overscroll.OverScrollDecoratorHelper

/**
 * Full-span horizontal carousel row for embedding song shelves (such as Recently Played)
 * inside a vertical/grid RecyclerView ConcatAdapter.
 */
class HorizontalSongsRowAdapter(
    private val items: MutableList<AlbumItem?>
) : RecyclerView.Adapter<HorizontalSongsRowAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val recycler = LayoutInflater.from(parent.context)
            .inflate(R.layout.horizontal_songs_row_item, parent, false) as RecyclerView
        recycler.layoutManager = LinearLayoutManager(
            parent.context,
            LinearLayoutManager.HORIZONTAL,
            false
        )
        recycler.attachSnapHelper()
        OverScrollDecoratorHelper.setUpOverScroll(
            recycler,
            OverScrollDecoratorHelper.ORIENTATION_HORIZONTAL
        )
        return ViewHolder(recycler)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.recyclerView.adapter = ActivityMainPopularSongs(items)
    }

    override fun getItemCount(): Int = if (items.isEmpty()) 0 else 1

    class ViewHolder(val recyclerView: RecyclerView) : RecyclerView.ViewHolder(recyclerView)
}
