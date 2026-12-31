package com.harsh.shah.saavnmp3.utils

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetDialog
import android.widget.Toast
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.records.SongResponse
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork

object MiniPlayerHelper {
    private val handler = Handler(Looper.getMainLooper())
    private var activeActivity: AppCompatActivity? = null
    
    private val updateRunnable = object : Runnable {
        override fun run() {
            val act = activeActivity
            if (act != null && !act.isFinishing && !act.isDestroyed) {
                updatePlayBar(act)
                handler.postDelayed(this, 1000)
            }
        }
    }
    
    fun initMiniPlayer(activity: AppCompatActivity) {
        val playBar = activity.findViewById<View>(R.id.play_bar_background) 
            ?: activity.findViewById<View>(R.id.mini_player) 
            ?: return
        
        MotionHelper.applyPressScale(playBar, 0.98f)
        playBar.setOnClickListener {
            if (!MusicPlayerManager.MUSIC_ID.isNullOrBlank()) {
                activity.startActivity(
                    Intent(activity, MusicOverviewActivity::class.java).apply {
                        putExtra("id", MusicPlayerManager.MUSIC_ID)
                        putExtra("from_mini_player", true)
                    }
                )
                @Suppress("DEPRECATION")
                activity.overridePendingTransition(R.anim.player_slide_up, R.anim.tab_fade_out)
            }
        }
        
        activity.findViewById<View>(R.id.play_bar_play_pause_icon)?.setOnClickListener { view ->
            MotionHelper.pop(view, 1.16f)
            MusicPlayerManager.togglePlayPause()
            updatePlayBar(activity)
        }
        
        activity.findViewById<View>(R.id.play_bar_prev_icon)?.setOnClickListener { view ->
            MotionHelper.pop(view, 1.14f)
            MusicPlayerManager.prevTrack()
            handler.postDelayed({ updatePlayBar(activity) }, 100)
        }
        
        activity.findViewById<View>(R.id.play_bar_next_icon)?.setOnClickListener { view ->
            MotionHelper.pop(view, 1.14f)
            MusicPlayerManager.nextTrack()
            handler.postDelayed({ updatePlayBar(activity) }, 100)
        }

        activity.findViewById<View>(R.id.play_bar_queue_icon)?.setOnClickListener { view ->
            MotionHelper.pop(view, 1.14f)
            showQueueBottomSheet(activity)
        }

        // Top-bar "Now Playing" shortcut button (MainActivity only) — opens the
        // full player screen. TV-only: on phones the bottom mini-player bar is
        // thumb-reachable, but on TV the bottom bar is hard to reach via D-pad.
        activity.findViewById<View>(R.id.now_playing_button)?.setOnClickListener {
            if (!MusicPlayerManager.MUSIC_ID.isNullOrBlank()) {
                activity.startActivity(
                    Intent(activity, MusicOverviewActivity::class.java).apply {
                        putExtra("id", MusicPlayerManager.MUSIC_ID)
                        putExtra("from_mini_player", true)
                    }
                )
            }
        }
    }
    
    fun onActivityResume(activity: AppCompatActivity) {
        activeActivity = activity
        handler.removeCallbacks(updateRunnable)
        handler.post(updateRunnable)
    }
    
    fun onActivityPause(activity: AppCompatActivity) {
        MusicPlayerManager.savePlaybackSession(sync = true)
        if (activeActivity == activity) {
            activeActivity = null
            handler.removeCallbacks(updateRunnable)
        }
    }
    
    private data class RenderedState(
        var coverUrl: String? = null,
        var playState: Boolean? = null,
        var title: String? = null,
        var desc: String? = null,
        var color: Int? = null
    )

    private val renderedStates = java.util.WeakHashMap<View, RenderedState>()

    fun updatePlayBar(activity: AppCompatActivity) {
        val playBar = activity.findViewById<View>(R.id.play_bar_background) 
            ?: activity.findViewById<View>(R.id.mini_player) 
            ?: return
        val isTv = TvFocusHelper.isTvDevice(activity)
        
        // TV-only shortcut: only surface the top-bar button on TV devices.
        val nowPlayingButton = activity.findViewById<View>(R.id.now_playing_button)
        if (nowPlayingButton != null && !TvFocusHelper.isTvDevice(activity)) {
            nowPlayingButton.visibility = View.GONE
        }

        if (MusicPlayerManager.MUSIC_ID.isNullOrBlank()) {
            playBar.visibility = View.GONE
            nowPlayingButton?.visibility = View.GONE
            return
        } else {
            if (isTv) {
                // TV: bottom bar is hard to reach with the D-pad — hide it.
                // The top-bar Now Playing button is the shortcut instead.
                playBar.visibility = View.GONE
            } else {
                playBar.visibility = View.VISIBLE
            }
            if (isTv) {
                nowPlayingButton?.visibility = View.VISIBLE
            }
        }

        val state = renderedStates.getOrPut(playBar) { RenderedState() }
        
        val titleText = activity.findViewById<TextView>(R.id.play_bar_music_title)
        val descText = activity.findViewById<TextView>(R.id.play_bar_music_desc)
        val coverImage = activity.findViewById<ImageView>(R.id.play_bar_cover_image)
        val playPauseIcon = activity.findViewById<ImageView>(R.id.play_bar_play_pause_icon)
        val prevIcon = activity.findViewById<ImageView>(R.id.play_bar_prev_icon)
        val nextIcon = activity.findViewById<ImageView>(R.id.play_bar_next_icon)
        
        if (state.title != MusicPlayerManager.MUSIC_TITLE) {
            state.title = MusicPlayerManager.MUSIC_TITLE
            titleText?.text = MusicPlayerManager.MUSIC_TITLE
        }
        if (state.desc != MusicPlayerManager.MUSIC_DESCRIPTION) {
            state.desc = MusicPlayerManager.MUSIC_DESCRIPTION
            descText?.text = MusicPlayerManager.MUSIC_DESCRIPTION
        }
        
        if (coverImage != null && state.coverUrl != MusicPlayerManager.IMAGE_URL) {
            state.coverUrl = MusicPlayerManager.IMAGE_URL
            if (!MusicPlayerManager.IMAGE_URL.isNullOrBlank()) {
                try {
                    Glide.with(coverImage)
                        .load(MusicPlayerManager.IMAGE_URL)
                        .placeholder(R.drawable.baseline_album_24)
                        .error(R.drawable.baseline_album_24)
                        .into(coverImage)
                } catch (e: Exception) {
                    Log.e("MiniPlayerHelper", "Error loading image: ${e.message}")
                    coverImage.setImageResource(R.drawable.baseline_album_24)
                }
            } else {
                coverImage.setImageResource(R.drawable.baseline_album_24)
            }
        }
        
        val isPlaying = MusicPlayerManager.isPlayerPlaying()
        if (playPauseIcon != null && state.playState != isPlaying) {
            state.playState = isPlaying
            playPauseIcon.setImageResource(
                if (isPlaying) R.drawable.baseline_pause_24 else R.drawable.play_arrow_24px
            )
        }
        
        if (state.color != MusicPlayerManager.IMAGE_BG_COLOR) {
            state.color = MusicPlayerManager.IMAGE_BG_COLOR
            val gradientDrawable = GradientDrawable()
            gradientDrawable.setColor(MusicPlayerManager.IMAGE_BG_COLOR)
            gradientDrawable.cornerRadius = 16f * activity.resources.displayMetrics.density
            playBar.background = gradientDrawable
            
            titleText?.setTextColor(MusicPlayerManager.TEXT_ON_IMAGE_COLOR1)
            descText?.setTextColor(MusicPlayerManager.TEXT_ON_IMAGE_COLOR1)
            
            val tintList = ColorStateList.valueOf(MusicPlayerManager.TEXT_ON_IMAGE_COLOR)
            playPauseIcon?.imageTintList = tintList
            prevIcon?.imageTintList = tintList
            nextIcon?.imageTintList = tintList
            activity.findViewById<ImageView>(R.id.play_bar_queue_icon)?.imageTintList = tintList
        }

        // Update the thin progress bar at the bottom of the mini-player
        val progressBar = activity.findViewById<View>(R.id.play_bar_progress)
        val posMs = MusicPlayerManager.getDisplayPositionMs()
        val durMs = MusicPlayerManager.getDisplayDurationMs()
        val progressVal = if (durMs > 0L) {
            ((posMs.toFloat() / durMs) * 1000).toInt().coerceIn(0, 1000)
        } else {
            0
        }
        if (progressBar is com.harsh.shah.saavnmp3.utils.customview.WavyProgressBar) {
            progressBar.progress = progressVal
            progressBar.setPlaying(isPlaying)
            progressBar.setWaveColor(MusicPlayerManager.TEXT_ON_IMAGE_COLOR)
        } else if (progressBar is android.widget.ProgressBar) {
            progressBar.progress = progressVal
            progressBar.progressTintList = ColorStateList.valueOf(MusicPlayerManager.TEXT_ON_IMAGE_COLOR)
        }
    }

    fun showQueueBottomSheet(activity: AppCompatActivity) {
        // TV: framework list dialog — native D-pad highlight/selection, no
        // custom focus plumbing. Selecting a row plays it.
        if (TvFocusHelper.isTvDevice(activity)) {
            showQueueTvDialog(activity)
            return
        }

        val dialogView = activity.layoutInflater.inflate(R.layout.dialog_queue, null)
        val bottomSheetDialog = BottomSheetDialog(activity, R.style.MyBottomSheetDialogTheme)
        bottomSheetDialog.setContentView(dialogView)
        val dismissSheet = { bottomSheetDialog.dismiss() }

        val nowPlayingCover = dialogView.findViewById<ImageView>(R.id.now_playing_cover)
        val nowPlayingTitle = dialogView.findViewById<TextView>(R.id.now_playing_title)
        val nowPlayingArtist = dialogView.findViewById<TextView>(R.id.now_playing_artist)
        val queueRecyclerView = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.queue_recycler_view)
        val queueProgressBar = dialogView.findViewById<android.widget.ProgressBar>(R.id.queue_progress_bar)
        val queueEmptyTv = dialogView.findViewById<TextView>(R.id.queue_empty_tv)
        val clearQueueBtn = dialogView.findViewById<TextView>(R.id.btn_clear_queue)

        // Setup Now Playing
        nowPlayingTitle.text = if (MusicPlayerManager.MUSIC_TITLE.isNullOrBlank()) "Not Playing" else MusicPlayerManager.MUSIC_TITLE
        nowPlayingArtist.text = if (MusicPlayerManager.MUSIC_DESCRIPTION.isNullOrBlank()) "Melotune" else MusicPlayerManager.MUSIC_DESCRIPTION
        if (!MusicPlayerManager.IMAGE_URL.isNullOrBlank()) {
            try {
                Glide.with(nowPlayingCover)
                    .load(MusicPlayerManager.IMAGE_URL)
                    .placeholder(R.drawable.baseline_album_24)
                    .error(R.drawable.baseline_album_24)
                    .into(nowPlayingCover)
            } catch (_: Exception) {
                nowPlayingCover.setImageResource(R.drawable.baseline_album_24)
            }
        } else {
            nowPlayingCover.setImageResource(R.drawable.baseline_album_24)
        }

        queueRecyclerView.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(activity)

        val queue = MusicPlayerManager.trackQueue ?: ArrayList()
        val pos = queue.indexOf(MusicPlayerManager.MUSIC_ID)
            .takeIf { it >= 0 }
            ?.also { MusicPlayerManager.track_position = it }
            ?: MusicPlayerManager.track_position.coerceAtLeast(0)
        val upcomingIds = if (pos >= 0 && pos < queue.size - 1) {
            queue.subList(pos + 1, queue.size).filterNotNull()
        } else {
            ArrayList()
        }

        clearQueueBtn?.setOnClickListener {
            if (pos >= 0 && pos < queue.size - 1) {
                while (queue.size > pos + 1) {
                    queue.removeAt(queue.size - 1)
                }
                MusicPlayerManager.savePlaybackSession()
                queueRecyclerView.visibility = View.GONE
                queueEmptyTv.visibility = View.VISIBLE
                Toast.makeText(activity, "Upcoming queue cleared", Toast.LENGTH_SHORT).show()
            }
        }

        if (upcomingIds.isEmpty()) {
            queueEmptyTv.visibility = View.VISIBLE
            queueRecyclerView.visibility = View.GONE
            queueProgressBar.visibility = View.GONE
        } else {
            queueEmptyTv.visibility = View.GONE
            queueRecyclerView.visibility = View.GONE
            queueProgressBar.visibility = View.VISIBLE

            val idsString = upcomingIds.joinToString(",")
            ApiManager(activity).retrieveSongsByIds(idsString, object : RequestNetwork.RequestListener {
                override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                    try {
                        val songResponse = Gson().fromJson(response, SongResponse::class.java)
                        if (songResponse.success && !songResponse.data.isNullOrEmpty()) {
                            val byId = songResponse.data.filterNotNull().associateBy { it.id }
                            val songList = upcomingIds.mapNotNull { byId[it] }.toMutableList()
                            
                            queueProgressBar.visibility = View.GONE
                            queueRecyclerView.visibility = View.VISIBLE
                            
                            val adapter = com.harsh.shah.saavnmp3.adapters.QueueSongsAdapter(
                                songList,
                                onSongClick = { itemIndex ->
                                    val clickedSong = songList.getOrNull(itemIndex)
                                    val targetId = clickedSong?.id
                                    if (!targetId.isNullOrBlank()) {
                                        var absIdx = -1
                                        for (i in (pos + 1) until queue.size) {
                                            if (queue[i] == targetId) {
                                                absIdx = i
                                                break
                                            }
                                        }
                                        if (absIdx >= 0) {
                                            MusicPlayerManager.track_position = absIdx
                                        }
                                        MusicPlayerManager.MUSIC_ID = targetId
                                        MusicPlayerManager.playTrack()
                                        dismissSheet()
                                    }
                                },
                                onRemoveClick = { itemIndex ->
                                    val absoluteIndex = pos + 1 + itemIndex
                                    if (absoluteIndex < queue.size) {
                                        queue.removeAt(absoluteIndex)
                                        songList.removeAt(itemIndex)
                                        MusicPlayerManager.savePlaybackSession()
                                        queueRecyclerView.adapter?.notifyItemRemoved(itemIndex)
                                        if (songList.isEmpty()) {
                                            queueEmptyTv.visibility = View.VISIBLE
                                            queueRecyclerView.visibility = View.GONE
                                        }
                                        Toast.makeText(activity, "Removed from queue", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onOrderChanged = { fromItem, toItem ->
                                    // fromItem / toItem are indices within the adapter's songList (upcoming only)
                                    // Map back to absolute positions in the full queue
                                    val absoluteFrom = pos + 1 + fromItem
                                    val absoluteTo   = pos + 1 + toItem
                                    if (absoluteFrom in queue.indices && absoluteTo in queue.indices) {
                                        val id = queue.removeAt(absoluteFrom)
                                        queue.add(absoluteTo, id)
                                        MusicPlayerManager.savePlaybackSession()
                                    }
                                }
                            )
                            adapter.attachDragHelper(queueRecyclerView)
                            queueRecyclerView.adapter = adapter
                        } else {
                            queueProgressBar.visibility = View.GONE
                            queueEmptyTv.visibility = View.VISIBLE
                        }
                    } catch (e: Exception) {
                        Log.e("MiniPlayerHelper", "Error parsing queue response", e)
                        queueProgressBar.visibility = View.GONE
                        queueEmptyTv.visibility = View.VISIBLE
                    }
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    queueProgressBar.visibility = View.GONE
                    queueEmptyTv.visibility = View.VISIBLE
                }
            })
        }

        bottomSheetDialog.show()
    }

    /**
     * TV-only queue as a framework list dialog. Selecting a row plays it;
     * D-pad highlight/selection is handled natively by the framework.
     */
    private fun showQueueTvDialog(activity: AppCompatActivity) {
        val queue = MusicPlayerManager.trackQueue ?: ArrayList()
        val pos = MusicPlayerManager.track_position
        val upcomingIds = if (pos >= 0 && pos < queue.size - 1) {
            queue.subList(pos + 1, queue.size).filterNotNull()
        } else {
            ArrayList()
        }

        if (upcomingIds.isEmpty()) {
            android.app.AlertDialog.Builder(activity)
                .setTitle("Up Next")
                .setMessage("Queue is empty. Add songs to see them here.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val progressDialog = android.app.AlertDialog.Builder(activity)
            .setTitle("Up Next")
            .setMessage("Loading queue...")
            .setCancelable(true)
            .show()

        val idsString = upcomingIds.joinToString(",")
        ApiManager(activity).retrieveSongsByIds(idsString, object : RequestNetwork.RequestListener {
            override fun onResponse(
                tag: String?,
                response: String?,
                responseHeaders: HashMap<String?, Any?>?
            ) {
                try {
                    val songResponse = Gson().fromJson(response, SongResponse::class.java)
                    val songList = songResponse.data?.filterNotNull()
                    if (!songResponse.success || songList.isNullOrEmpty()) {
                        progressDialog.dismiss()
                        android.app.AlertDialog.Builder(activity)
                            .setTitle("Up Next")
                            .setMessage("Queue is empty.")
                            .setPositiveButton("OK", null)
                            .show()
                        return
                    }

                    val labels = songList.mapIndexed { i, s ->
                        "${i + 1}. ${s.name()}\n${s.artists?.primary?.firstOrNull()?.name() ?: ""}"
                    }
                    progressDialog.dismiss()

                    com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                        .setTitle("Up Next")
                        .setItems(labels.toTypedArray()) { dialog, which ->
                            val absoluteIndex = pos + 1 + which
                            if (absoluteIndex < queue.size) {
                                MusicPlayerManager.track_position = absoluteIndex
                                MusicPlayerManager.MUSIC_ID = queue[absoluteIndex]
                                MusicPlayerManager.playTrack()
                            }
                            dialog.dismiss()
                        }
                        .setNegativeButton("Close", null)
                        .show()
                } catch (e: Exception) {
                    Log.e("MiniPlayerHelper", "Error parsing queue response", e)
                    progressDialog.dismiss()
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                progressDialog.dismiss()
            }
        })
    }
}
