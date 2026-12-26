package com.harsh.shah.saavnmp3.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.harsh.shah.saavnmp3.R

/**
 * 2x2 Bento quick-access header for SavedLibrariesActivity inspired by modern streaming apps.
 */
class LibraryBentoHeaderAdapter(
    private val likedCount: Int,
    private val downloadedCollectionCount: Int,
    private val onOpenLiked: () -> Unit,
    private val onOpenDownloads: () -> Unit,
    private val onOpenStats: () -> Unit,
    private val onImportMusic: () -> Unit
) : RecyclerView.Adapter<LibraryBentoHeaderAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.library_bento_header, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.likedCountText.text = "$likedCount ${if (likedCount == 1) "song" else "songs"}"
        holder.downloadsCountText.text = if (downloadedCollectionCount > 0) {
            "$downloadedCollectionCount ${if (downloadedCollectionCount == 1) "collection" else "collections"}"
        } else {
            "Offline tracks"
        }

        holder.likedCard.setOnClickListener { onOpenLiked() }
        holder.downloadsCard.setOnClickListener { onOpenDownloads() }
        holder.statsCard.setOnClickListener { onOpenStats() }
        holder.importCard.setOnClickListener { onImportMusic() }
    }

    override fun getItemCount(): Int = 1

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val likedCard: View = itemView.findViewById(R.id.bento_liked_card)
        val likedCountText: TextView = itemView.findViewById(R.id.bento_liked_count)
        val downloadsCard: View = itemView.findViewById(R.id.bento_downloads_card)
        val downloadsCountText: TextView = itemView.findViewById(R.id.bento_downloads_count)
        val statsCard: View = itemView.findViewById(R.id.bento_stats_card)
        val importCard: View = itemView.findViewById(R.id.bento_import_card)
    }
}
