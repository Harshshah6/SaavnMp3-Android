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

        playBar.clipToOutline = true
        playBar.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                val radius = 20f * view.resources.displayMetrics.density
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
        if (!TvFocusHelper.isTvDevice(activity)) {
            playBar.findViewById<View>(R.id.play_bar_prev_icon)?.visibility = View.GONE
        }
        attachSwipeToSkip(activity, playBar)
        
        playBar.setOnClickListener {
            if (!MusicPlayerManager.MUSIC_ID.isNullOrBlank()) {
                activity.startActivity(
                    Intent(activity, MusicOverviewActivity::class.java).apply {
                        putExtra("id", MusicPlayerManager.MUSIC_ID)
                        putExtra("from_mini_player", true)
                    }
                )
            }
        }
        
        activity.findViewById<View>(R.id.play_bar_play_pause_icon)?.setOnClickListener {
            MusicPlayerManager.togglePlayPause()
            updatePlayBar(activity)
        }
        
        activity.findViewById<View>(R.id.play_bar_prev_icon)?.setOnClickListener { view ->
            view.alpha = 0.5f
            view.animate().alpha(1.0f).setDuration(200).start()
            MusicPlayerManager.prevTrack()
            handler.postDelayed({ updatePlayBar(activity) }, 100)
        }
        
        activity.findViewById<View>(R.id.play_bar_next_icon)?.setOnClickListener { view ->
            view.alpha = 0.5f
            view.animate().alpha(1.0f).setDuration(200).start()
            MusicPlayerManager.nextTrack()
            handler.postDelayed({ updatePlayBar(activity) }, 100)
        }

        activity.findViewById<View>(R.id.play_bar_queue_icon)?.setOnClickListener {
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
    
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun attachSwipeToSkip(activity: AppCompatActivity, playBar: View) {
        val touchSlop = android.view.ViewConfiguration.get(activity).scaledTouchSlop
        val density = activity.resources.displayMetrics.density
        val triggerThresholdPx = 54f * density
        var downX = 0f
        var downY = 0f
        var isSwiping = false

        playBar.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    isSwiping = false
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!isSwiping &&
                        kotlin.math.abs(dx) > touchSlop &&
                        kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.25f
                    ) {
                        isSwiping = true
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    if (isSwiping) {
                        v.translationX = (dx * 0.42f).coerceIn(-120f * density, 120f * density)
                        v.alpha = 1f - (kotlin.math.abs(dx) / (260f * density)).coerceIn(0f, 0.35f)
                    }
                    isSwiping
                }
                android.view.MotionEvent.ACTION_UP -> {
                    val dx = event.rawX - downX
                    if (isSwiping) {
                        when {
                            dx <= -triggerThresholdPx -> {
                                v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                MusicPlayerManager.nextTrack()
                            }
                            dx >= triggerThresholdPx -> {
                                v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                MusicPlayerManager.prevTrack()
                            }
                        }
                        v.animate()
                            .translationX(0f)
                            .alpha(1f)
                            .setDuration(220L)
                            .setInterpolator(android.view.animation.OvershootInterpolator(0.9f))
                            .start()
                        true
                    } else {
                        v.translationX = 0f
                        v.alpha = 1f
                        v.performClick()
                        true
                    }
                }
                android.view.MotionEvent.ACTION_CANCEL -> {
                    v.animate().translationX(0f).alpha(1f).setDuration(180L).start()
                    isSwiping = false
                    false
                }
                else -> false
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
        val container = activity.findViewById<View>(R.id.mini_player)
        val playBar = activity.findViewById<View>(R.id.play_bar_background) 
            ?: container
            ?: return
        val visibilityTarget = container ?: playBar
        val isTv = TvFocusHelper.isTvDevice(activity)
        
        // TV-only shortcut: only surface the top-bar button on TV devices.
        val nowPlayingButton = activity.findViewById<View>(R.id.now_playing_button)
        if (nowPlayingButton != null && !TvFocusHelper.isTvDevice(activity)) {
            nowPlayingButton.visibility = View.GONE
        }

        if (MusicPlayerManager.MUSIC_ID.isNullOrBlank()) {
            visibilityTarget.visibility = View.GONE
            playBar.visibility = View.GONE
            nowPlayingButton?.visibility = View.GONE
            return
        } else {
            if (isTv) {
                // TV: bottom bar is hard to reach with the D-pad — hide it.
                // The top-bar Now Playing button is the shortcut instead.
                visibilityTarget.visibility = View.GONE
                playBar.visibility = View.GONE
            } else {
                visibilityTarget.visibility = View.VISIBLE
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
        val cleanArtist = MusicPlayerManager.resolveCurrentArtistName()
            .takeIf { it.isNotBlank() && it != "Unknown Artist" }
            ?: MusicPlayerManager.MUSIC_DESCRIPTION.orEmpty()
        if (state.desc != cleanArtist) {
            state.desc = cleanArtist
            descText?.text = cleanArtist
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
            val density = activity.resources.displayMetrics.density
            val surfaceHigh = androidx.core.content.ContextCompat.getColor(
                activity,
                R.color.surfaceContainerHigh
            )
            val isNightMode = (activity.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val rawBg = MusicPlayerManager.IMAGE_BG_COLOR
            val targetBg = if (android.graphics.Color.alpha(rawBg) < 32) {
                surfaceHigh
            } else {
                val opaqueArt = androidx.core.graphics.ColorUtils.setAlphaComponent(rawBg, 255)
                val blendRatio = if (isNightMode) 0.28f else 0.22f
                androidx.core.graphics.ColorUtils.blendARGB(surfaceHigh, opaqueArt, blendRatio)
            }
            val startBg = (playBar.getTag(R.id.play_bar_background) as? Int) ?: targetBg
            playBar.setTag(R.id.play_bar_background, targetBg)

            val isDarkBg = androidx.core.graphics.ColorUtils.calculateLuminance(targetBg) < 0.42
            val strokeColor = if (isDarkBg) 0x26FFFFFF else 0x1F000000
            val titleTint = if (isDarkBg) 0xFFF5F7F6.toInt() else 0xFF111413.toInt()
            val subTint = if (isDarkBg) 0xFFC8D0CD.toInt() else 0xFF47504C.toInt()

            playBar.findViewById<TextView>(R.id.play_bar_music_title)?.setTextColor(titleTint)
            playBar.findViewById<TextView>(R.id.play_bar_music_desc)?.setTextColor(subTint)
            val iconList = androidx.core.graphics.ColorUtils.setAlphaComponent(titleTint, 235)
            val tintList = android.content.res.ColorStateList.valueOf(iconList)
            playBar.findViewById<ImageView>(R.id.play_bar_prev_icon)?.imageTintList = tintList
            playBar.findViewById<ImageView>(R.id.play_bar_play_pause_icon)?.imageTintList = tintList
            playBar.findViewById<ImageView>(R.id.play_bar_next_icon)?.imageTintList = tintList
            playBar.findViewById<ImageView>(R.id.play_bar_queue_icon)?.imageTintList = tintList
            (playBar.findViewById<View>(R.id.play_bar_progress) as? com.google.android.material.progressindicator.LinearProgressIndicator)?.let { lp ->
                lp.setIndicatorColor(titleTint)
                lp.trackColor = androidx.core.graphics.ColorUtils.setAlphaComponent(titleTint, 40)
            }
            playBar.setTag(R.id.play_bar_music_title, titleTint)

            (playBar.getTag(R.id.play_bar_cover_image) as? android.animation.ValueAnimator)?.cancel()
            val animator = android.animation.ValueAnimator.ofArgb(startBg, targetBg).apply {
                duration = 280L
                addUpdateListener { va ->
                    val animatedColor = va.animatedValue as Int
                    val gd = GradientDrawable().apply {
                        setColor(animatedColor)
                        cornerRadius = 20f * density
                        setStroke((1f * density).toInt().coerceAtLeast(1), strokeColor)
                    }
                    playBar.background = gd
                }
                start()
            }
            playBar.setTag(R.id.play_bar_cover_image, animator)
        }

        val activeProgressTint = (playBar.getTag(R.id.play_bar_music_title) as? Int)
            ?: MusicPlayerManager.TEXT_ON_IMAGE_COLOR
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
            progressBar.setWaveColor(activeProgressTint)
        } else if (progressBar is android.widget.ProgressBar) {
            progressBar.progress = progressVal
            progressBar.progressTintList = ColorStateList.valueOf(activeProgressTint)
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
        val cleanArtist = MusicPlayerManager.resolveCurrentArtistName()
            .takeIf { it.isNotBlank() && it != "Unknown Artist" }
            ?: MusicPlayerManager.MUSIC_DESCRIPTION
        nowPlayingArtist.text = if (cleanArtist.isNullOrBlank()) "Melotune" else cleanArtist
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
        val pos = MusicPlayerManager.track_position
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
                            val songList = songResponse.data.filterNotNull().toMutableList()
                            
                            queueProgressBar.visibility = View.GONE
                            queueRecyclerView.visibility = View.VISIBLE
                            
                            val adapter = com.harsh.shah.saavnmp3.adapters.QueueSongsAdapter(
                                songList,
                                onSongClick = { itemIndex ->
                                    val absoluteIndex = pos + 1 + itemIndex
                                    if (absoluteIndex < queue.size) {
                                        MusicPlayerManager.track_position = absoluteIndex
                                        MusicPlayerManager.MUSIC_ID = queue[absoluteIndex]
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
