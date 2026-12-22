package com.harsh.shah.saavnmp3.adapters

import android.content.Intent
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.ArtistProfileActivity
import com.harsh.shah.saavnmp3.activities.ListActivity
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.databinding.ItemQuickPickBinding
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.model.BasicDataRecord
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.QuickPicksManager

class QuickPicksAdapter(
    private val items: MutableList<QuickPicksManager.QuickPickItem>,
    private val onItemsChanged: () -> Unit
) : RecyclerView.Adapter<QuickPicksAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: ItemQuickPickBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemQuickPickBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val ctx = holder.itemView.context

        holder.binding.quickPickTitle.text = item.title
        holder.binding.quickPickSubtitle.text = item.subtitle.ifBlank {
            item.type.replaceFirstChar { it.uppercase() }
        }

        Glide.with(holder.binding.quickPickCover)
            .load(item.imageUrl.ifBlank { null })
            .placeholder(R.drawable.baseline_album_24)
            .error(R.drawable.baseline_album_24)
            .into(holder.binding.quickPickCover)

        holder.itemView.setOnClickListener {
            when (item.type) {
                QuickPicksManager.TYPE_ARTIST -> {
                    ctx.startActivity(
                        Intent(ctx, ArtistProfileActivity::class.java)
                            .putExtra("data", Gson().toJson(BasicDataRecord(item.id, item.title, "", item.imageUrl)))
                    )
                }
                QuickPicksManager.TYPE_ALBUM, QuickPicksManager.TYPE_PLAYLIST -> {
                    ctx.startActivity(
                        Intent(ctx, ListActivity::class.java)
                            .putExtra("type", item.type)
                            .putExtra("id", item.id)
                            .putExtra("data", Gson().toJson(AlbumItem(item.title, item.subtitle, item.imageUrl, item.id)))
                    )
                }
                else -> {
                    MusicPlayerManager.beginUserSelection(item.id, listOf(item.id), 0)
                    ctx.startActivity(
                        Intent(ctx, MusicOverviewActivity::class.java)
                            .putExtra("id", item.id)
                    )
                }
            }
        }

        holder.itemView.setOnLongClickListener {
            MaterialAlertDialogBuilder(ctx)
                .setTitle("Unpin \"${item.title}\"?")
                .setMessage("Remove this item from Home Quick Picks.")
                .setPositiveButton("Unpin") { _, _ ->
                    QuickPicksManager.unpin(ctx, item.id)
                    onItemsChanged()
                }
                .setNegativeButton("Cancel", null)
                .show()
            true
        }
    }

    override fun getItemCount(): Int = items.size
}
