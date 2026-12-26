package com.harsh.shah.saavnmp3.adapters

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.ListActivity
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.databinding.ItemArtistAlbumCardBinding
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.AlbumSearch
import com.harsh.shah.saavnmp3.records.AlbumsSearch
import com.harsh.shah.saavnmp3.records.SongResponse.Song
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader

class ActivityArtistProfileTopAlbumsAdapter(private val data: MutableList<AlbumsSearch.Data.Results?>) :
    RecyclerView.Adapter<ActivityArtistProfileTopAlbumsAdapter.ViewHolder?>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val v = android.view.LayoutInflater.from(parent.context).inflate(
            if (viewType == 1) R.layout.item_artist_album_card else R.layout.artist_profile_view_top_songs_shimmer,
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

        val item = data[position] ?: return
        val itemView = ItemArtistAlbumCardBinding.bind(holder.itemView)
        itemView.coverTitle.text = item.name()
        itemView.coverPlayed.text = listOfNotNull(
            item.year?.toString()?.takeIf { it.isNotBlank() },
            item.language?.toString()?.takeIf { it.isNotBlank() }
        ).joinToString(" • ").ifEmpty { "Album" }

        val images = item.image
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
            val adapterPos = holder.bindingAdapterPosition
            val target = data.getOrNull(adapterPos) ?: return@setOnClickListener
            showAlbumActionsSheet(v.context, target)
        }

        holder.itemView.setOnLongClickListener { v ->
            val adapterPos = holder.bindingAdapterPosition
            val target = data.getOrNull(adapterPos) ?: return@setOnLongClickListener false
            showAlbumActionsSheet(v.context, target)
            true
        }

        holder.itemView.setOnClickListener { v ->
            val adapterPos = holder.bindingAdapterPosition
            val target = data.getOrNull(adapterPos) ?: return@setOnClickListener
            openAlbum(v.context, target)
        }
    }

    companion object {
        fun openAlbum(ctx: Context, item: AlbumsSearch.Data.Results) {
            val itemImages = item.image
            val itemUrl = if (itemImages.isNullOrEmpty()) "" else itemImages[itemImages.size - 1]?.url ?: ""
            val albumItem = AlbumItem(item.id, item.name(), itemUrl, item.id)
            ctx.startActivity(
                Intent(ctx, ListActivity::class.java)
                    .putExtra("data", Gson().toJson(albumItem))
                    .putExtra("type", "album")
                    .putExtra("id", item.id)
            )
        }

        private fun fetchAlbumSongs(
            ctx: Context,
            albumId: String,
            onLoaded: (List<Song>) -> Unit
        ) {
            val spm = SharedPreferenceManager.getInstance(ctx)
            val cached = spm.getAlbumResponseById(albumId)
            val cachedSongs = cached?.data?.songs?.filterNotNull().orEmpty()
            if (cachedSongs.isNotEmpty()) {
                onLoaded(cachedSongs)
                return
            }
            ApiManager(ctx).retrieveAlbumById(albumId, object : RequestNetwork.RequestListener {
                override fun onResponse(
                    tag: String?,
                    response: String?,
                    responseHeaders: HashMap<String?, Any?>?
                ) {
                    try {
                        val albumSearch = Gson().fromJson(response, AlbumSearch::class.java)
                        if (albumSearch?.success == true && albumSearch.data != null) {
                            spm.setAlbumResponseById(albumSearch.data.id ?: albumId, albumSearch)
                            val songs = albumSearch.data.songs?.filterNotNull().orEmpty()
                            if (songs.isNotEmpty()) {
                                onLoaded(songs)
                                return
                            }
                        }
                        Toast.makeText(ctx, "No tracks found in album", Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {
                        Toast.makeText(ctx, "Failed to load album tracks", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    Toast.makeText(ctx, "Network error loading album", Toast.LENGTH_SHORT).show()
                }
            })
        }

        private fun showPlaylistPickerForAlbum(ctx: Context, songs: List<Song>) {
            val spm = SharedPreferenceManager.getInstance(ctx)
            val libs = spm.savedLibrariesData?.lists
                ?.filterNotNull()
                ?.filter { it.isCreatedByUser && !SharedPreferenceManager.isLikedSongsLibrary(it) }
                .orEmpty()
            if (libs.isEmpty()) {
                Toast.makeText(ctx, "Create a playlist in Library first", Toast.LENGTH_SHORT).show()
                return
            }
            val names = libs.map { it.name ?: "Playlist" }.toTypedArray()
            MaterialAlertDialogBuilder(ctx)
                .setTitle("Add Album to Playlist")
                .setItems(names) { _, which ->
                    val chosen = libs.getOrNull(which) ?: return@setItems
                    val savedData = spm.savedLibrariesData ?: return@setItems
                    val targetIdx = savedData.lists?.indexOfFirst { it?.id == chosen.id } ?: -1
                    if (targetIdx < 0) return@setItems
                    val target = savedData.lists?.get(targetIdx) ?: return@setItems
                    val listSongs = target.songs?.toMutableList() ?: mutableListOf()
                    var addedCount = 0
                    for (song in songs) {
                        val id = song.id ?: continue
                        if (listSongs.none { it?.id == id }) {
                            val img = song.image?.lastOrNull()?.url.orEmpty()
                            val sub = song.artists?.primary?.mapNotNull { it?.name }?.joinToString(", ").orEmpty()
                            listSongs.add(SavedLibraries.Library.Songs(id, song.name(), sub, img))
                            addedCount++
                        }
                    }
                    val updatedLib = target.copy(songs = listSongs)
                    savedData.lists[targetIdx] = updatedLib
                    spm.savedLibrariesData = savedData
                    chosen.id?.let { id ->
                        if (spm.getSavedLibraryDataById(id) != null) {
                            spm.setSavedLibraryDataById(id, updatedLib)
                        }
                    }
                    Toast.makeText(
                        ctx,
                        if (addedCount > 0) "Added $addedCount tracks to \"${updatedLib.name}\"" else "All tracks already in \"${updatedLib.name}\"",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        fun showAlbumActionsSheet(ctx: Context, item: AlbumsSearch.Data.Results) {
            val density = ctx.resources.displayMetrics.density
            val sheet = BottomSheetDialog(ctx, R.style.MyBottomSheetDialogTheme)
            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bottom_sheet_background)
                val pad = (16 * density).toInt()
                setPadding(pad, (12 * density).toInt(), pad, (28 * density).toInt())
            }
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
                val navBottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom
                val pad = (16 * density).toInt()
                v.setPadding(pad, (12 * density).toInt(), pad, (22 * density).toInt() + navBottom)
                insets
            }
            val handle = View(ctx).apply {
                setBackgroundResource(R.drawable.m3_bottom_sheet_drag_handle)
                layoutParams = LinearLayout.LayoutParams((36 * density).toInt(), (4 * density).toInt()).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = (14 * density).toInt()
                }
            }
            root.addView(handle)

            val imgUrl = item.image?.lastOrNull()?.url.orEmpty()
            val header = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_tonal_tile)
                val p = (10 * density).toInt()
                setPadding(p, p, p, p)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12 * density).toInt() }
            }
            val coverCard = MaterialCardView(ctx).apply {
                radius = 10 * density
                cardElevation = 0f
                strokeWidth = 0
                layoutParams = LinearLayout.LayoutParams((44 * density).toInt(), (44 * density).toInt()).apply {
                    marginEnd = (12 * density).toInt()
                }
            }
            val coverIv = ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                if (imgUrl.isNotEmpty()) {
                    Glide.with(this).load(imgUrl).placeholder(R.drawable.baseline_album_24).into(this)
                } else {
                    setImageResource(R.drawable.baseline_album_24)
                }
            }
            coverCard.addView(coverIv)
            header.addView(coverCard)

            val headerTextCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            headerTextCol.addView(TextView(ctx).apply {
                text = item.name()
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(ctx, R.color.textMain))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            headerTextCol.addView(TextView(ctx).apply {
                text = listOfNotNull(
                    item.year?.toString()?.takeIf { it.isNotBlank() },
                    item.language?.toString()?.takeIf { it.isNotBlank() }
                ).joinToString(" • ").ifEmpty { "Album" }
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(ctx, R.color.textSec))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            header.addView(headerTextCol)
            root.addView(header)

            fun addBentoRow(left: Triple<String, Int, () -> Unit>, right: Triple<String, Int, () -> Unit>) {
                val bentoRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (8 * density).toInt() }
                }
                listOf(left, right).forEachIndexed { idx, (label, iconRes, onClick) ->
                    val card = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setBackgroundResource(R.drawable.bg_tonal_tile)
                        val pv = (13 * density).toInt()
                        val ph = (10 * density).toInt()
                        setPadding(ph, pv, ph, pv)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx == 0) marginEnd = (4 * density).toInt() else marginStart = (4 * density).toInt()
                        }
                        setOnClickListener {
                            sheet.dismiss()
                            onClick()
                        }
                    }
                    card.addView(ImageView(ctx).apply {
                        setImageResource(iconRes)
                        imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.textMain))
                        layoutParams = LinearLayout.LayoutParams((22 * density).toInt(), (22 * density).toInt()).apply {
                            bottomMargin = (5 * density).toInt()
                        }
                    })
                    card.addView(TextView(ctx).apply {
                        text = label
                        textSize = 13f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(ContextCompat.getColor(ctx, R.color.textMain))
                        maxLines = 1
                    })
                    bentoRow.addView(card)
                }
                root.addView(bentoRow)
            }

            fun addAction(label: String, iconRes: Int, onClick: () -> Unit) {
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_tonal_tile)
                    val p = (13 * density).toInt()
                    setPadding(p, p, p, p)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (7 * density).toInt() }
                    setOnClickListener {
                        sheet.dismiss()
                        onClick()
                    }
                }
                val icon = ImageView(ctx).apply {
                    setImageResource(iconRes)
                    imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.textMain))
                    layoutParams = LinearLayout.LayoutParams((20 * density).toInt(), (20 * density).toInt()).apply {
                        marginEnd = (12 * density).toInt()
                    }
                }
                val tv = TextView(ctx).apply {
                    text = label
                    textSize = 14.5f
                    setTextColor(ContextCompat.getColor(ctx, R.color.textMain))
                }
                row.addView(icon)
                row.addView(tv)
                root.addView(row)
            }

            val albumId = item.id.orEmpty()
            addBentoRow(
                Triple("Play", R.drawable.play_arrow_24px) {
                    if (albumId.isEmpty()) return@Triple
                    fetchAlbumSongs(ctx, albumId) { songs ->
                        val ids = songs.mapNotNull { it.id }.takeIf { it.isNotEmpty() } ?: return@fetchAlbumSongs
                        MusicPlayerManager.cancelAutoplay()
                        MusicPlayerManager.trackQueue?.clear()
                        MusicPlayerManager.trackQueue?.addAll(ids)
                        MusicPlayerManager.track_position = 0
                        ctx.startActivity(Intent(ctx, MusicOverviewActivity::class.java).putExtra("id", ids.first()))
                    }
                },
                Triple("Shuffle", R.drawable.shuffle_24px) {
                    if (albumId.isEmpty()) return@Triple
                    fetchAlbumSongs(ctx, albumId) { songs ->
                        val ids = songs.mapNotNull { it.id }.shuffled().takeIf { it.isNotEmpty() } ?: return@fetchAlbumSongs
                        MusicPlayerManager.cancelAutoplay()
                        MusicPlayerManager.trackQueue?.clear()
                        MusicPlayerManager.trackQueue?.addAll(ids)
                        MusicPlayerManager.track_position = 0
                        ctx.startActivity(Intent(ctx, MusicOverviewActivity::class.java).putExtra("id", ids.first()))
                    }
                }
            )
            addBentoRow(
                Triple("Play Next", R.drawable.ic_queue_music) {
                    if (albumId.isEmpty()) return@Triple
                    fetchAlbumSongs(ctx, albumId) { songs ->
                        val ids = songs.mapNotNull { it.id }.takeIf { it.isNotEmpty() } ?: return@fetchAlbumSongs
                        val q = MusicPlayerManager.trackQueue ?: ArrayList<String?>().also { MusicPlayerManager.trackQueue = it }
                        val insertAt = if (q.isEmpty()) 0 else (MusicPlayerManager.track_position + 1).coerceIn(0, q.size)
                        q.addAll(insertAt, ids)
                        Toast.makeText(ctx, "Playing ${ids.size} tracks next", Toast.LENGTH_SHORT).show()
                    }
                },
                Triple("Add to Queue", R.drawable.ic_queue_music) {
                    if (albumId.isEmpty()) return@Triple
                    fetchAlbumSongs(ctx, albumId) { songs ->
                        val ids = songs.mapNotNull { it.id }.takeIf { it.isNotEmpty() } ?: return@fetchAlbumSongs
                        val q = MusicPlayerManager.trackQueue ?: ArrayList<String?>().also { MusicPlayerManager.trackQueue = it }
                        q.addAll(ids)
                        Toast.makeText(ctx, "Added ${ids.size} tracks to queue", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            addAction("Add to Playlist", R.drawable.round_add_24) {
                if (albumId.isEmpty()) return@addAction
                fetchAlbumSongs(ctx, albumId) { songs ->
                    showPlaylistPickerForAlbum(ctx, songs)
                }
            }
            addAction("Download", R.drawable.baseline_download_for_offline_24) {
                if (albumId.isEmpty()) return@addAction
                fetchAlbumSongs(ctx, albumId) { songs ->
                    TrackDownloader.downloadAlbum(
                        ctx,
                        albumTitle = item.name(),
                        songs = songs,
                        collectionId = albumId,
                        collectionType = "album"
                    )
                    Toast.makeText(ctx, "Downloading \"${item.name()}\"", Toast.LENGTH_SHORT).show()
                }
            }
            addAction("View Album", R.drawable.baseline_album_24) {
                openAlbum(ctx, item)
            }
            addAction("Share", R.drawable.share_24px) {
                val shareText = buildString {
                    append(item.name())
                    if (!item.url.isNullOrBlank()) append("\n${item.url}")
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                ctx.startActivity(Intent.createChooser(shareIntent, "Share"))
            }

            val scroll = androidx.core.widget.NestedScrollView(ctx).apply {
                isFillViewport = true
                addView(root)
            }
            sheet.setContentView(scroll)
            com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.extendToBottomEdge(sheet)
            sheet.show()
        }
    }

    override fun getItemCount(): Int = data.size

    override fun getItemViewType(position: Int): Int {
        return if (data[position]?.id == "<shimmer>") 0 else 1
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
}
