package com.harsh.shah.saavnmp3.activities

import android.animation.ValueAnimator
import android.app.ProgressDialog
import android.content.ComponentName
import android.content.DialogInterface
import android.content.Intent
import android.content.ServiceConnection
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.ListAdapter
import android.widget.SeekBar
import android.widget.SeekBar.OnSeekBarChangeListener
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.BaseApplicationClass
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.databinding.ActivityMusicOverviewBinding
import com.harsh.shah.saavnmp3.databinding.MusicOverviewMoreInfoBottomSheetBinding
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.model.BasicDataRecord
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.SongResponse
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries.Library
import com.harsh.shah.saavnmp3.services.ActionPlaying
import com.harsh.shah.saavnmp3.services.MusicService
import com.harsh.shah.saavnmp3.services.MusicService.MyBinder
import com.harsh.shah.saavnmp3.utils.ArtworkBlurHelper
import com.harsh.shah.saavnmp3.utils.EdgeToEdgeHelper
import com.harsh.shah.saavnmp3.utils.EqualizerSheetHelper
import com.harsh.shah.saavnmp3.utils.LyricsCardGenerator
import com.harsh.shah.saavnmp3.utils.LyricsRomanizer
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.PlayerAppearancePrefs
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader
import com.harsh.shah.saavnmp3.utils.TrackDownloader.TrackDownloadListener
import com.harsh.shah.saavnmp3.utils.customview.BottomSheetItemView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.google.android.material.color.MaterialColors
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.core.net.toUri
import androidx.core.view.isVisible
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.databinding.RecommendationsBottomSheetBinding
import com.harsh.shah.saavnmp3.databinding.SleepTimerBottomSheetBinding
import com.harsh.shah.saavnmp3.adapters.ActivityListSongsItemAdapter
import com.harsh.shah.saavnmp3.utils.RecommendationManager
import com.harsh.shah.saavnmp3.utils.SleepTimerManager
import com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager
import android.graphics.Rect
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration

class MusicOverviewActivity : AppCompatActivity(), ActionPlaying, ServiceConnection {
    private val TAG = "MusicOverviewActivity"

    private val handler = Handler(Looper.getMainLooper())
    var binding: ActivityMusicOverviewBinding? = null
    private var SONG_URL = ""
    private var ID_FROM_EXTRA: String? = ""
    private var IMAGE_URL: String? = ""
    var musicService: MusicService? = null
    private var currentLyricsList: List<Pair<Long, String>>? = null
    private var lyricsAdapter: LyricsAdapter? = null
    private var currentLyricsRecyclerView: androidx.recyclerview.widget.RecyclerView? = null
    private var lyricsRomanizeEnabled: Boolean = false
    private var currentLyricsOffsetMs: Long = 0L
    private var pendingAutoEqCallback: ((String) -> Unit)? = null
    private val autoEqFileLauncher =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
            val callback = pendingAutoEqCallback
            pendingAutoEqCallback = null
            if (uri != null && callback != null) {
                val content = EqualizerSheetHelper.readTextFromUri(this, uri)
                if (!content.isNullOrBlank()) {
                    callback(content)
                } else {
                    Toast.makeText(this, "Selected file is empty or unreadable", Toast.LENGTH_SHORT).show()
                }
            }
        }
    // Last values pushed by the per-second updateTrackInfo() tick — re-setting
    // the title/description text (even to an equal string) restarts the
    // marquee, and re-loading the cover / swapping the play icon every tick
    // needlessly re-lays-out the Now Playing hierarchy.
    private var lastNowPlayingCoverUrl: String? = null
    private var lastPlayPauseIconRes: Int = 0
    private var lastGradientCoverUrl: String? = null
    private var lastBackdropBitmap: Bitmap? = null
    private var currentGradientTopColor: Int = 0
    private var gradientAnimator: ValueAnimator? = null
    private var vinylSpinAnimator: android.animation.ObjectAnimator? = null
    private var lastCoverScalePlaying: Boolean? = null

    /** Subtle scale pop feedback for clickable Now Playing controls. */
    private fun playIconPopAnimation(target: View) {
        val isTvFocused = target.hasFocus() &&
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this)
        val baseScale = if (isTvFocused) 1.12f else 1.0f
        target.animate().cancel()
        target.animate()
            .scaleX(baseScale * 0.86f)
            .scaleY(baseScale * 0.86f)
            .setDuration(75L)
            .withEndAction {
                target.animate()
                    .scaleX(baseScale * 1.08f)
                    .scaleY(baseScale * 1.08f)
                    .setDuration(110L)
                    .setInterpolator(android.view.animation.OvershootInterpolator(2.2f))
                    .withEndAction {
                        target.animate()
                            .scaleX(baseScale)
                            .scaleY(baseScale)
                            .setDuration(90L)
                            .start()
                    }
                    .start()
            }
            .start()
    }

    private fun resolveSurfaceColor(): Int {
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val fallback = resources.getColor(
            if (isDark) R.color.background_dark else R.color.background_light,
            theme
        )
        val root = binding?.main ?: return fallback
        return MaterialColors.getColor(root, com.google.android.material.R.attr.colorSurface, fallback)
    }

    private fun animateBackgroundGradient(targetTopColor: Int) {
        val root = binding?.main ?: return
        val surfaceColor = resolveSurfaceColor()
        val startColor = if (currentGradientTopColor != 0) currentGradientTopColor else surfaceColor
        gradientAnimator?.cancel()
        gradientAnimator = ValueAnimator.ofArgb(startColor, targetTopColor).apply {
            duration = 550L
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                val top = anim.animatedValue as Int
                currentGradientTopColor = top
                val upperMid = ColorUtils.blendARGB(surfaceColor, top, 0.74f)
                val mid = ColorUtils.blendARGB(surfaceColor, top, 0.42f)
                val lowMid = ColorUtils.blendARGB(surfaceColor, top, 0.16f)
                root.background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(top, upperMid, mid, lowMid, surfaceColor)
                )
            }
            start()
        }
    }

    private fun updateBackgroundGradientFromBitmap(bitmap: Bitmap?, key: String) {
        lastGradientCoverUrl = key
        lastBackdropBitmap = bitmap
        val style = PlayerAppearancePrefs.getBackdropStyle(this)
        val surfaceColor = resolveSurfaceColor()
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        when (style) {
            PlayerAppearancePrefs.BackdropStyle.PURE_BLACK -> {
                gradientAnimator?.cancel()
                binding?.ambientMeshView?.setPlaying(false)
                binding?.ambientMeshView?.visibility = View.GONE
                binding?.backdropBlurImage?.visibility = View.GONE
                binding?.backdropScrimView?.visibility = View.GONE
                binding?.main?.setBackgroundColor(
                    if (isDark) android.graphics.Color.BLACK else surfaceColor
                )
            }
            PlayerAppearancePrefs.BackdropStyle.BLURRED_ART -> {
                gradientAnimator?.cancel()
                binding?.ambientMeshView?.setPlaying(false)
                binding?.ambientMeshView?.visibility = View.GONE
                binding?.main?.setBackgroundColor(surfaceColor)
                val scrimTop = if (isDark) ColorUtils.setAlphaComponent(android.graphics.Color.BLACK, 130)
                else ColorUtils.setAlphaComponent(surfaceColor, 175)
                val scrimBot = if (isDark) ColorUtils.setAlphaComponent(android.graphics.Color.BLACK, 205)
                else ColorUtils.setAlphaComponent(surfaceColor, 232)
                binding?.backdropScrimView?.apply {
                    background = GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(scrimTop, scrimBot)
                    )
                    visibility = View.VISIBLE
                }
                if (bitmap == null) {
                    binding?.backdropBlurImage?.visibility = View.GONE
                    return
                }
                lifecycleScope.launch(Dispatchers.Default) {
                    val blurred = ArtworkBlurHelper.getBlurredBitmap(key, bitmap, 24)
                    withContext(Dispatchers.Main) {
                        if (isDestroyed || isFinishing || lastGradientCoverUrl != key) return@withContext
                        binding?.backdropBlurImage?.let { blurView ->
                            blurView.setImageBitmap(blurred)
                            if (blurView.visibility != View.VISIBLE) {
                                blurView.alpha = 0f
                                blurView.visibility = View.VISIBLE
                                blurView.animate().alpha(1f).setDuration(350L).start()
                            }
                        }
                    }
                }
            }
            PlayerAppearancePrefs.BackdropStyle.AMBIENT_MESH -> {
                gradientAnimator?.cancel()
                binding?.backdropBlurImage?.visibility = View.GONE
                binding?.backdropScrimView?.visibility = View.GONE
                binding?.main?.setBackgroundColor(surfaceColor)
                if (bitmap == null) {
                    binding?.ambientMeshView?.apply {
                        visibility = View.VISIBLE
                        setPaletteColors(surfaceColor, surfaceColor, surfaceColor, surfaceColor)
                        setPlaying(MusicPlayerManager.isPlayerPlaying())
                    }
                    return
                }
                Palette.from(bitmap).generate { palette ->
                    if (isDestroyed || isFinishing || lastGradientCoverUrl != key) return@generate
                    val fallbackPrimary = ThemeManager.getPrimaryColor(this)
                    val rawPrimary = if (isDark) {
                        palette?.vibrantSwatch?.rgb ?: palette?.darkVibrantSwatch?.rgb ?: palette?.dominantSwatch?.rgb ?: fallbackPrimary
                    } else {
                        palette?.lightVibrantSwatch?.rgb ?: palette?.vibrantSwatch?.rgb ?: palette?.dominantSwatch?.rgb ?: fallbackPrimary
                    }
                    val rawSecondary = palette?.darkMutedSwatch?.rgb ?: palette?.mutedSwatch?.rgb ?: rawPrimary
                    val rawAccent = palette?.lightMutedSwatch?.rgb ?: palette?.vibrantSwatch?.rgb ?: rawPrimary

                    val meshSurface = if (isDark) ColorUtils.blendARGB(surfaceColor, rawPrimary, 0.14f) else surfaceColor
                    val c1 = ColorUtils.blendARGB(surfaceColor, rawPrimary, if (isDark) 0.72f else 0.42f)
                    val c2 = ColorUtils.blendARGB(surfaceColor, rawSecondary, if (isDark) 0.65f else 0.36f)
                    val c3 = ColorUtils.blendARGB(surfaceColor, rawAccent, if (isDark) 0.55f else 0.32f)

                    binding?.ambientMeshView?.apply {
                        if (visibility != View.VISIBLE) {
                            alpha = 0f
                            visibility = View.VISIBLE
                            animate().alpha(1f).setDuration(350L).start()
                        }
                        setPaletteColors(meshSurface, c1, c2, c3)
                        setPlaying(MusicPlayerManager.isPlayerPlaying())
                    }
                }
            }
            PlayerAppearancePrefs.BackdropStyle.GRADIENT -> {
                binding?.ambientMeshView?.setPlaying(false)
                binding?.ambientMeshView?.visibility = View.GONE
                binding?.backdropBlurImage?.visibility = View.GONE
                binding?.backdropScrimView?.visibility = View.GONE
                if (bitmap == null) {
                    animateBackgroundGradient(surfaceColor)
                    return
                }
                Palette.from(bitmap).generate { palette ->
                    if (isDestroyed || isFinishing || lastGradientCoverUrl != key) return@generate
                    val rawSwatch = if (isDark) {
                        palette?.vibrantSwatch?.rgb
                            ?: palette?.darkVibrantSwatch?.rgb
                            ?: palette?.mutedSwatch?.rgb
                            ?: palette?.darkMutedSwatch?.rgb
                            ?: palette?.dominantSwatch?.rgb
                    } else {
                        palette?.lightVibrantSwatch?.rgb
                            ?: palette?.vibrantSwatch?.rgb
                            ?: palette?.lightMutedSwatch?.rgb
                            ?: palette?.dominantSwatch?.rgb
                    }
                    val targetTop = if (rawSwatch != null) {
                        val hsl = FloatArray(3)
                        ColorUtils.colorToHSL(rawSwatch, hsl)
                        if (isDark) {
                            hsl[2] = hsl[2].coerceAtMost(0.36f)
                            if (hsl[1] > 0.12f) hsl[2] = hsl[2].coerceAtLeast(0.20f)
                        } else {
                            hsl[2] = hsl[2].coerceIn(0.62f, 0.84f)
                        }
                        val balancedColor = ColorUtils.HSLToColor(hsl)
                        ColorUtils.blendARGB(surfaceColor, balancedColor, if (isDark) 0.78f else 0.56f)
                    } else {
                        surfaceColor
                    }
                    animateBackgroundGradient(targetTop)
                }
            }
        }
    }

    private fun updateBackgroundGradientFromUrl(url: String?) {
        if (url.isNullOrBlank()) {
            lastGradientCoverUrl = null
            updateBackgroundGradientFromBitmap(null, "")
            return
        }
        if (lastGradientCoverUrl == url) return
        lastGradientCoverUrl = url
        Glide.with(this)
            .asBitmap()
            .load(url)
            .override(128, 128)
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    if (isDestroyed || isFinishing || lastGradientCoverUrl != url) return
                    updateBackgroundGradientFromBitmap(resource, url)
                }

                override fun onLoadCleared(placeholder: Drawable?) = Unit

                override fun onLoadFailed(errorDrawable: Drawable?) {
                    if (!isDestroyed && !isFinishing && lastGradientCoverUrl == url) {
                        updateBackgroundGradientFromBitmap(null, "")
                    }
                }
            })
    }

    inner class LyricsAdapter(private val lyrics: List<Pair<Long, String>>) : androidx.recyclerview.widget.RecyclerView.Adapter<LyricsAdapter.ViewHolder>() {
        var activeIndex = -1

        inner class ViewHolder(val textView: android.widget.TextView) : androidx.recyclerview.widget.RecyclerView.ViewHolder(textView)

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = android.view.LayoutInflater.from(parent.context).inflate(R.layout.item_lyric, parent, false) as android.widget.TextView
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val rawText = lyrics[position].second
            val text = if (lyricsRomanizeEnabled) LyricsRomanizer.romanize(rawText) else rawText
            holder.textView.text = text
            
            holder.textView.animate().cancel()
            holder.textView.setShadowLayer(0f, 0f, 0f, 0)
            if (position == activeIndex) {
                holder.textView.setTypeface(null, android.graphics.Typeface.BOLD)
                holder.textView.setTextColor(android.graphics.Color.WHITE)
                holder.textView.textSize = 20f
                holder.textView.alpha = 1f
            } else {
                holder.textView.setTypeface(null, android.graphics.Typeface.NORMAL)
                holder.textView.setTextColor(0x99FFFFFF.toInt())
                holder.textView.textSize = 15.5f
                holder.textView.alpha = 0.6f
            }
            
            holder.textView.setOnClickListener {
                val targetTime = (lyrics[position].first + currentLyricsOffsetMs).coerceAtLeast(0L)
                MusicPlayerManager.player?.seekTo(targetTime)
                updateTime(targetTime, currentLyricsRecyclerView, instantSnap = false)
            }

            holder.textView.setOnLongClickListener {
                showShareLyricCardDialog(position)
                true
            }
        }

        override fun getItemCount() = lyrics.size

        fun updateTime(
            timeInMillis: Long,
            recyclerView: androidx.recyclerview.widget.RecyclerView?,
            instantSnap: Boolean = false
        ) {
            if (lyrics.isEmpty()) return
            var newIndex = -1
            for (i in lyrics.indices) {
                if (lyrics[i].first + currentLyricsOffsetMs <= timeInMillis) {
                    newIndex = i
                } else {
                    break
                }
            }

            val indexChanged = newIndex != activeIndex
            if (indexChanged) {
                val oldIndex = activeIndex
                activeIndex = newIndex
                if (oldIndex != -1) notifyItemChanged(oldIndex)
                if (activeIndex != -1) notifyItemChanged(activeIndex)
            }

            if ((indexChanged || instantSnap) && activeIndex != -1 && recyclerView != null && recyclerView.isVisible) {
                scrollToActiveLine(recyclerView, instantSnap)
            }
        }

        private fun scrollToActiveLine(
            recyclerView: androidx.recyclerview.widget.RecyclerView,
            instantSnap: Boolean
        ) {
            val targetPos = activeIndex
            if (targetPos < 0 || !recyclerView.isVisible) return
            val layoutManager = recyclerView.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager
                ?: return

            val performCenterScroll = {
                if (recyclerView.isVisible && targetPos == activeIndex) {
                    if (instantSnap && recyclerView.height > 0) {
                        val childHeight = recyclerView.getChildAt(0)?.height?.takeIf { it > 0 }
                            ?: (recyclerView.height / 5)
                        val offset = ((recyclerView.height - childHeight) / 2).coerceAtLeast(0)
                        layoutManager.scrollToPositionWithOffset(targetPos, offset)
                    } else {
                        val smoothScroller = object : androidx.recyclerview.widget.LinearSmoothScroller(recyclerView.context) {
                            override fun calculateDtToFit(viewStart: Int, viewEnd: Int, boxStart: Int, boxEnd: Int, snapPreference: Int): Int {
                                return (boxStart + (boxEnd - boxStart) / 2) - (viewStart + (viewEnd - viewStart) / 2)
                            }

                            override fun calculateSpeedPerPixel(displayMetrics: android.util.DisplayMetrics): Float {
                                return 100f / displayMetrics.densityDpi
                            }
                        }
                        smoothScroller.targetPosition = targetPos
                        layoutManager.startSmoothScroll(smoothScroller)
                    }
                }
            }

            if (instantSnap || recyclerView.height == 0 || recyclerView.isLayoutRequested) {
                recyclerView.post { performCenterScroll() }
            } else {
                performCenterScroll()
            }
        }
    }

    private var artistsList: MutableList<SongResponse.Artist> = ArrayList()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isActivityRecreated = false
        showData()
    }

    private var touchDownX = 0f
    private var touchDownY = 0f
    private var isTouchOverSeekbar = false
    private var velocityTracker: VelocityTracker? = null
    private var touchSlop = 0
    private var isActivityRecreated = false

    // @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        isActivityRecreated = savedInstanceState != null
        binding = ActivityMusicOverviewBinding.inflate(layoutInflater)
        setContentView(binding!!.getRoot())
        EdgeToEdgeHelper.enableTransparentSystemBars(this)
        findViewById<View>(R.id.__toolbar)?.let {
            EdgeToEdgeHelper.applyTopSystemBarPadding(it)
        }
        ((binding!!.PlayPauseIconBg.parent as? View)?.parent as? View)?.let {
            EdgeToEdgeHelper.applyBottomSystemBarPadding(it)
        }
        applyCoverStyle()
        applyCoverPlaybackMotion(MusicPlayerManager.isPlayerPlaying(), immediate = true)

        touchSlop = ViewConfiguration.get(this).scaledTouchSlop

        val primaryColor = ThemeManager.getPrimaryColor(this)
        binding!!.PlayPauseIconBg.setCardBackgroundColor(android.graphics.Color.TRANSPARENT)
        binding!!.playPauseImage.imageTintList = ColorStateList.valueOf(resources.getColor(R.color.textMain, null))
        binding!!.seekbar.progressTintList = ColorStateList.valueOf(primaryColor)
        binding!!.seekbar.thumbTintList = ColorStateList.valueOf(primaryColor)

        if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this)) {
            // TV: small transport buttons need an obvious focus state — scale
            // up on focus on top of the tv_control_focus ring from the layout.
            val tvButtonScale = 1.12f
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvFocusScale(binding!!.shuffleIcon, tvButtonScale)
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvFocusScale(binding!!.prevIcon, tvButtonScale)
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvFocusScale(binding!!.playPauseImage, tvButtonScale)
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvFocusScale(binding!!.nextIcon, tvButtonScale)
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvFocusScale(binding!!.repeatIcon, tvButtonScale)
        }

        // Static truncation without marquee scrolling on Now Playing title & description

        val toggleLyrics = {
            val parent = binding!!.root as android.view.ViewGroup
            val transition = android.transition.Fade()
            transition.duration = 300
            android.transition.TransitionManager.beginDelayedTransition(parent, transition)

            if (binding!!.lyricsRecycler.isVisible) {
                binding!!.lyricsRecycler.visibility = View.GONE
                binding!!.coverImageCard.visibility = View.VISIBLE
                binding!!.coverArtFrame?.let { frame ->
                    frame.layoutParams = frame.layoutParams.apply {
                        height = resources.getDimensionPixelSize(com.intuit.sdp.R.dimen._210sdp)
                    }
                }
                binding!!.lyricsIcon.imageTintList = ColorStateList.valueOf(resources.getColor(R.color.textSec, null))
            } else {
                binding!!.lyricsRecycler.visibility = View.VISIBLE
                binding!!.coverImageCard.visibility = View.GONE
                binding!!.coverArtFrame?.let { frame ->
                    frame.layoutParams = frame.layoutParams.apply {
                        height = resources.getDimensionPixelSize(com.intuit.sdp.R.dimen._260sdp)
                    }
                }
                binding!!.lyricsIcon.imageTintList = ColorStateList.valueOf(resources.getColor(R.color.textMain, null))

                val p = MusicPlayerManager.player
                if (p != null) {
                    lyricsAdapter?.updateTime(p.currentPosition, currentLyricsRecyclerView, instantSnap = true)
                }
            }
        }

        binding!!.lyricsIcon.setOnClickListener {
            playIconPopAnimation(it)
            if (currentLyricsList.isNullOrEmpty()) return@setOnClickListener
            toggleLyrics()
        }

        binding!!.lyricsIcon.setOnLongClickListener {
            if (currentLyricsList.isNullOrEmpty()) return@setOnLongClickListener false
            showLyricsOptionsDialog()
            true
        }

        binding!!.coverImageCard.setOnClickListener {
            val tapLyricsEnabled = SettingsSharedPrefManager(this).tapAlbumLyricsToggle
            if (!tapLyricsEnabled) return@setOnClickListener
            if (currentLyricsList.isNullOrEmpty()) return@setOnClickListener
            toggleLyrics()
        }

        binding!!.queueIcon?.setOnClickListener {
            playIconPopAnimation(it)
            com.harsh.shah.saavnmp3.utils.MiniPlayerHelper.showQueueBottomSheet(this)
        }

        if ((MusicPlayerManager.trackQueue?.size ?: 0) <= 1) binding!!.shuffleIcon.visibility = View.INVISIBLE

        binding!!.playPauseImage.setOnClickListener(View.OnClickListener { _: View? ->
            try {
                playIconPopAnimation(binding!!.PlayPauseIconBg)
                if (MusicPlayerManager.player == null) {
                    Log.e(TAG, "Player is null, cannot toggle playback")
                    Toast.makeText(this, "Media player not ready. Try again.", Toast.LENGTH_SHORT)
                        .show()
                    return@OnClickListener
                }

                // Toggle play/pause using MusicPlayerManager
                Log.i(TAG, "Play/Pause button clicked")
                MusicPlayerManager.togglePlayPause()

                // Update UI based on new state
                if (MusicPlayerManager.isPlayerPlaying()) {
                    binding!!.playPauseImage.setImageResource(R.drawable.baseline_pause_24)
                } else {
                    binding!!.playPauseImage.setImageResource(R.drawable.play_arrow_24px)
                }
                updateSeekbar()
            } catch (e: Exception) {
                Log.e(TAG, "Error toggling playback", e)
                Toast.makeText(this, "Error controlling playback. Try again.", Toast.LENGTH_SHORT)
                    .show()
            }
        })

        binding!!.seekbar.max = 1000

        binding!!.seekbar.setOnSeekBarChangeListener(object : OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, i: Int, b: Boolean) {
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val p = MusicPlayerManager.player
                val duration = MusicPlayerManager.getDisplayDurationMs()
                if (duration > 0L) {
                    val playPosition = ((duration.toDouble() / 1000.0)
                            * binding!!.seekbar.progress).toLong().coerceIn(0L, duration)
                    if (com.harsh.shah.saavnmp3.cast.CastManager.isCasting()) {
                        com.harsh.shah.saavnmp3.cast.CastManager.seekTo(playPosition)
                    } else if (p != null && p.playbackState != Player.STATE_IDLE && p.duration > 0L) {
                        p.seekTo(playPosition)
                    } else {
                        MusicPlayerManager.pendingResumePositionMs = playPosition
                    }
                    binding!!.elapsedDuration.text = convertDuration(playPosition)
                    lyricsAdapter?.updateTime(playPosition, currentLyricsRecyclerView, instantSnap = true)
                    MusicPlayerManager.savePlaybackSession()
                }
            }
        })

        binding!!.nextIcon.setOnClickListener(View.OnClickListener {
            try {
                Log.i(TAG, "Next button clicked")
                if (MusicPlayerManager.player == null) {
                    Log.e(TAG, "Player is null, cannot skip to next track")
                    Toast.makeText(
                        this@MusicOverviewActivity,
                        "Media player not ready",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@OnClickListener
                }

                // Pop animation feedback
                playIconPopAnimation(binding!!.nextIcon)

                // Call next track method
                MusicPlayerManager.nextTrack()

                // Update UI state
                updateSeekbar()
                updateTrackInfo()

                // Make sure play icon reflects current state
                if (MusicPlayerManager.player?.isPlaying == true) {
                    binding!!.playPauseImage.setImageResource(R.drawable.baseline_pause_24)
                } else {
                    binding!!.playPauseImage.setImageResource(R.drawable.play_arrow_24px)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error skipping to next track", e)
                Toast.makeText(
                    this@MusicOverviewActivity,
                    "Error skipping to next track",
                    Toast.LENGTH_SHORT
                ).show()
            }
        })

        binding!!.prevIcon.setOnClickListener(View.OnClickListener {
            try {
                Log.i(TAG, "Previous button clicked")
                if (MusicPlayerManager.player == null) {
                    Log.e(TAG, "Player is null, cannot skip to previous track")
                    Toast.makeText(
                        this@MusicOverviewActivity,
                        "Media player not ready",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@OnClickListener
                }

                // Pop animation feedback
                playIconPopAnimation(binding!!.prevIcon)

                // If we're already at the beginning of the track, go to previous track
                // Otherwise just restart the current track
                val player = MusicPlayerManager.player
                if (player != null && player.currentPosition > 3000) {
                    player.seekTo(0)
                } else {
                    MusicPlayerManager.prevTrack()
                }

                // Update UI state
                updateSeekbar()
                updateTrackInfo()

                // Make sure play icon reflects current state
                if (MusicPlayerManager.player?.isPlaying == true) {
                    binding!!.playPauseImage.setImageResource(R.drawable.baseline_pause_24)
                } else {
                    binding!!.playPauseImage.setImageResource(R.drawable.play_arrow_24px)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error going to previous track", e)
                Toast.makeText(
                    this@MusicOverviewActivity,
                    "Error going to previous track",
                    Toast.LENGTH_SHORT
                ).show()
            }
        })

        binding!!.repeatIcon.setOnClickListener(View.OnClickListener {
            try {
                playIconPopAnimation(binding!!.repeatIcon)
                // Cycle through all three repeat modes
                val player = MusicPlayerManager.player ?: return@OnClickListener
                val currentMode: Int = player.repeatMode
                val newMode: Int
                val modeMessage: String?
                when (currentMode) {
                    Player.REPEAT_MODE_OFF -> {
                        newMode = Player.REPEAT_MODE_ONE
                        modeMessage = "Repeat One"
                    }

                    Player.REPEAT_MODE_ONE -> {
                        newMode = Player.REPEAT_MODE_ALL
                        modeMessage = "Repeat All"
                    }

                    Player.REPEAT_MODE_ALL -> newMode = Player.REPEAT_MODE_OFF
                    else -> newMode = Player.REPEAT_MODE_OFF
                }

                player.repeatMode = newMode
                MusicPlayerManager.savePlaybackSession()

                // Update UI to reflect the current mode
                updateRepeatButtonUI()
                Log.i(TAG, "Repeat mode changed to: $newMode")
            } catch (e: Exception) {
                Log.e(TAG, "Error changing repeat mode", e)
                Toast.makeText(
                    this@MusicOverviewActivity,
                    "Error changing repeat mode",
                    Toast.LENGTH_SHORT
                ).show()
            }
        })

        binding!!.shuffleIcon.setOnClickListener {
            playIconPopAnimation(it)
            val player = MusicPlayerManager.player
            val primaryColor = ThemeManager.getPrimaryColor(this)
            if (player != null) {
                player.shuffleModeEnabled = !player.shuffleModeEnabled
                MusicPlayerManager.savePlaybackSession()
                if (player.shuffleModeEnabled) binding!!.shuffleIcon.imageTintList =
                    ColorStateList.valueOf(primaryColor)
                else binding!!.shuffleIcon.imageTintList = ColorStateList.valueOf(
                    resources.getColor(R.color.textSec, null)
                )
            }
        }


        binding!!.likeIcon.setOnClickListener {
            playIconPopAnimation(it)
            toggleCurrentSongLike()
        }

        updateLikeIcon()

        binding?.castIcon?.setOnClickListener {
            playIconPopAnimation(it)
            com.harsh.shah.saavnmp3.cast.CastDeviceSheetHelper.show(this)
        }
        com.harsh.shah.saavnmp3.cast.CastManager.addListener(object : com.harsh.shah.saavnmp3.cast.CastManager.CastStateListener {
            override fun onCastDevicesUpdated(devices: List<com.harsh.shah.saavnmp3.cast.CastDevice>, scanning: Boolean) {}
            override fun onCastSessionChanged(connectedDevice: com.harsh.shah.saavnmp3.cast.CastDevice?, isRemotePlaying: Boolean) {
                val active = connectedDevice != null
                binding?.castIcon?.setImageResource(
                    if (active) R.drawable.ic_cast_connected_24 else R.drawable.ic_cast_24
                )
                binding?.castIcon?.imageTintList = ColorStateList.valueOf(
                    if (active) ThemeManager.getPrimaryColor(this@MusicOverviewActivity)
                    else resources.getColor(R.color.textMain, null)
                )
            }
        })
        binding!!.moreIcon.setOnClickListener(View.OnClickListener {
            playIconPopAnimation(binding!!.moreIcon)
            // TV: use a framework list dialog — native D-pad highlight/select.
            if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this@MusicOverviewActivity)) {
                showMoreOptionsTvDialog()
                return@OnClickListener
            }
            val _binding = MusicOverviewMoreInfoBottomSheetBinding
                .inflate(layoutInflater)

            // TV: show as a large centered dialog instead of a bottom sheet card
            val tvDialog = com.harsh.shah.saavnmp3.utils.TvFocusHelper
                .showCenteredDialogOrNull(this@MusicOverviewActivity, _binding.root)
            val bottomSheetDialog = if (tvDialog == null) {
                BottomSheetDialog(
                    this@MusicOverviewActivity,
                    R.style.MyBottomSheetDialogTheme
                ).apply {
                    setContentView(_binding.root)
                    com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.extendToBottomEdge(this)
                }
            } else null
            val dismissSheet = { tvDialog?.dismiss() ?: bottomSheetDialog?.dismiss() }
            _binding.albumTitle.text = binding!!.title.text.toString()
            _binding.albumSubTitle.text = binding!!.description.text.toString()
            Glide.with(_binding.coverImage)
                .load(IMAGE_URL)
                .placeholder(R.drawable.baseline_album_24)
                .error(R.drawable.baseline_album_24)
                .into(_binding.coverImage)
            val linearLayout = _binding.main

            _binding.goToAlbum.setOnClickListener(View.OnClickListener {
                val song = mSongResponse?.data?.getOrNull(0) ?: return@OnClickListener
                val album = song.album ?: return@OnClickListener
                dismissSheet()
                startActivity(
                    Intent(this@MusicOverviewActivity, ListActivity::class.java)
                        .putExtra("type", "album")
                        .putExtra("id", album.id)
                        .putExtra("data", Gson().toJson(AlbumItem(album.name(), "", "", album.id)))
                )
            })

            _binding.share.setOnClickListener {
                shareCurrentSong()
                dismissSheet()
            }

            _binding.addToLibrary.setOnClickListener(View.OnClickListener {
                val sharedPreferenceManager: SharedPreferenceManager =
                    SharedPreferenceManager.getInstance(this@MusicOverviewActivity)
                var savedLibraries = sharedPreferenceManager.savedLibrariesData
                if (savedLibraries == null) savedLibraries = SavedLibraries(ArrayList())
                val lists = savedLibraries.lists ?: emptyList()
                if (lists.isEmpty()) {
                    Snackbar.make(_binding.getRoot(), "No Libraries Found", Snackbar.LENGTH_SHORT)
                        .show()
                    return@OnClickListener
                }
                val userCreatedLibraries: MutableList<String?> = ArrayList()
                for (library in lists) {
                    if (library != null && library.isCreatedByUser) userCreatedLibraries.add(library.name)
                }

                val materialAlertDialogBuilder = getMaterialAlertDialogBuilder(
                    userCreatedLibraries, savedLibraries, sharedPreferenceManager
                )
                materialAlertDialogBuilder.show()
            })

            val song = mSongResponse?.data?.getOrNull(0) ?: return@OnClickListener

            updateDownloadButtonUI(song.name(), _binding)

            _binding.download.setOnClickListener(View.OnClickListener { v: View? ->
                startDownloadTrack(song, _binding)
            })

            _binding.castDeviceOption.setOnClickListener {
                dismissSheet()
                com.harsh.shah.saavnmp3.cast.CastDeviceSheetHelper.show(this@MusicOverviewActivity)
            }
            _binding.sleepTimer.setOnClickListener {
                dismissSheet()
                showSleepTimerBottomSheet()
            }

            _binding.playbackSpeed.setOnClickListener {
                dismissSheet()
                showPlaybackSpeedDialog()
            }

            _binding.equalizer.setOnClickListener {
                dismissSheet()
                openEqualizer()
            }

            for (artist in artistsList) {
                try {
                    val images = artist.image
                    val imgUrl = if (images.isNullOrEmpty())
                        ""
                    else
                        images.get(images.size - 1)?.url ?: ""
                    val bottomSheetItemView = BottomSheetItemView(
                        this@MusicOverviewActivity,
                        artist.name(), imgUrl, artist.id
                    )
                    bottomSheetItemView.setFocusable(true)
                    bottomSheetItemView.isClickable = true
                    bottomSheetItemView.setOnClickListener {
                        dismissSheet()
                        startActivity(
                            Intent(this@MusicOverviewActivity, ArtistProfileActivity::class.java)
                                .putExtra(
                                    "data", Gson().toJson(
                                        BasicDataRecord(artist.id, artist.name(), "", imgUrl)
                                    )
                                )
                        )
                    }
                    linearLayout.addView(bottomSheetItemView)
                } catch (e: Exception) {
                    Log.e(TAG, "BottomSheetDialog: ", e)
                }
            }
            if (tvDialog != null) {
                tvDialog.show()
            } else {
                bottomSheetDialog!!.setContentView(_binding.getRoot())
                bottomSheetDialog.create()
                bottomSheetDialog.show()
            }
        })

        showData()

        updateTrackInfo()
    }

    /**
     * TV-only "More options" as a framework list dialog. Framework list
     * dialogs have native D-pad highlight/selection — no custom focus code.
     */
    private fun showMoreOptionsTvDialog() {
        val song = mSongResponse?.data?.getOrNull(0) ?: run {
            Toast.makeText(this, "Song details not loaded yet", Toast.LENGTH_SHORT).show()
            return
        }
        val isDownloaded = TrackDownloader.isAlreadyDownloaded(song.name())

        val actions = mutableListOf<Pair<String, () -> Unit>>(
            (song.album?.let { "Go to Album: ${it.name()}" } ?: "Go to Album") to {
                val album = song.album
                if (album != null) {
                    startActivity(
                        Intent(this@MusicOverviewActivity, ListActivity::class.java)
                            .putExtra("type", "album")
                            .putExtra("id", album.id)
                            .putExtra(
                                "data",
                                Gson().toJson(AlbumItem(album.name(), "", "", album.id))
                            )
                    )
                }
            },
            "Add to Library" to {
                val sharedPreferenceManager = SharedPreferenceManager.getInstance(this)
                var savedLibraries = sharedPreferenceManager.savedLibrariesData
                if (savedLibraries == null) savedLibraries = SavedLibraries(ArrayList())
                val lists = savedLibraries.lists ?: emptyList()
                if (lists.isEmpty()) {
                    Snackbar.make(binding!!.root, "No Libraries Found", Snackbar.LENGTH_SHORT).show()
                } else {
                    val userCreated = lists.filterNotNull()
                        .filter { it.isCreatedByUser }
                        .map { it.name }
                    getMaterialAlertDialogBuilder(
                        userCreated.toMutableList() as MutableList<String?>,
                        savedLibraries,
                        sharedPreferenceManager
                    ).show()
                }
            },
            (if (isDownloaded) "Downloaded \u2713" else "Download") to {
                if (!isDownloaded) {
                    startDownloadTrack(song, null)
                }
            },
            "Recommendations" to { showRecommendationsBottomSheet() },
            "Sleep Timer" to { showSleepTimerBottomSheet() },
            "Playback Speed" to { showPlaybackSpeedDialog() },
            "Equalizer" to { openEqualizer() },
            "Player theme & cover style" to { showPlayerAppearanceDialog() }
        )
        if (!currentLyricsList.isNullOrEmpty()) {
            actions.add("Lyrics options & share" to { showLyricsOptionsDialog() })
        }
        artistsList.forEach { artist ->
            actions.add("Artist: ${artist.name()}" to {
                val images = artist.image
                val imgUrl = if (images.isNullOrEmpty()) "" else images[images.size - 1]?.url ?: ""
                startActivity(
                    Intent(this@MusicOverviewActivity, ArtistProfileActivity::class.java)
                        .putExtra(
                            "data",
                            Gson().toJson(BasicDataRecord(artist.id, artist.name(), "", imgUrl))
                        )
                )
            })
        }

        val labels = actions.map { it.first }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(binding?.title?.text ?: "More Options")
            .setItems(labels) { dialog, which ->
                actions.getOrNull(which)?.second?.invoke()
                dialog.dismiss()
            }
            .show()
    }

    private fun getMaterialAlertDialogBuilder(
        userCreatedLibraries: MutableList<String?>,
        savedLibraries: SavedLibraries, sharedPreferenceManager: SharedPreferenceManager
    ): MaterialAlertDialogBuilder {
        val materialAlertDialogBuilder = MaterialAlertDialogBuilder(
            this@MusicOverviewActivity
        )
        val listAdapter: ListAdapter = ArrayAdapter<String?>(
            this@MusicOverviewActivity, android.R.layout.simple_list_item_1,
            userCreatedLibraries
        )
        materialAlertDialogBuilder.setAdapter(
            listAdapter,
            DialogInterface.OnClickListener { _: DialogInterface?, i: Int ->
                // index = i;
                Log.i(TAG, "pickedLibrary: $i")

                val song = mSongResponse!!.data?.get(0) ?: return@OnClickListener

                val songs = Library.Songs(
                    song.id,
                    song.name(),
                    binding!!.description.text.toString(),
                    IMAGE_URL
                )

                savedLibraries.lists?.get(i)?.songs?.add(songs)
                sharedPreferenceManager.savedLibrariesData = savedLibraries
                Toast.makeText(
                    this@MusicOverviewActivity, "Added to " + savedLibraries.lists?.get(i)?.name,
                    Toast.LENGTH_SHORT
                ).show()
            })

        materialAlertDialogBuilder.setTitle("Select Library")
        return materialAlertDialogBuilder
    }

    override fun onResume() {
        super.onResume()

        // Set as current activity in ApplicationClass
        BaseApplicationClass.currentActivity = this

        // Bind to the service
        val intent = Intent(this, MusicService::class.java)
        bindService(intent, this, BIND_AUTO_CREATE)

        // Update UI with current playback state and user appearance settings
        applyCoverStyle()
        applyCoverPlaybackMotion(MusicPlayerManager.isPlayerPlaying(), immediate = true)
        updateBackgroundGradientFromBitmap(lastBackdropBitmap, lastGradientCoverUrl.orEmpty())
        if (MusicPlayerManager.player != null) {
            updateTrackInfo()
            updateSeekbar()
        }
    }

    override fun onPause() {
        super.onPause()
        MusicPlayerManager.savePlaybackSession(sync = true)

        // Remove callbacks to prevent leaks
        handler.removeCallbacks(runnable)
        mHandler.removeCallbacks(mUpdateTimeTask)

        // Unbind from service
        try {
            unbindService(this)
        } catch (e: Exception) {
            Log.e(TAG, "Error unbinding service", e)
        }
    }

    /**
     * TV support: route remote media keys (play/pause/next/prev/FF/RW) to the
     * player (TV-PP), and make D-pad center on the play/pause button toggle
     * playback (TV-PC). Touch behavior is unchanged.
     */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this)) {
            // D-pad center on the focused play/pause button acts as click already,
            // but when nothing is focused, OK toggles playback (TV-PC).
            if (event.action == android.view.KeyEvent.ACTION_DOWN &&
                event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER &&
                currentFocus == null
            ) {
                binding?.playPauseImage?.performClick()
                return true
            }
            if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.handleMediaKeyEvent(
                    event, MusicPlayerManager.player
                )
            ) {
                updateSeekbar()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        // Ensure we're not updating UI when activity is in background
        handler.removeCallbacks(runnable)
        mHandler.removeCallbacks(mUpdateTimeTask)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Final cleanup
        gradientAnimator?.cancel()
        vinylSpinAnimator?.cancel()
        binding?.ambientMeshView?.setPlaying(false)
        handler.removeCallbacks(runnable)
        mHandler.removeCallbacks(mUpdateTimeTask)
    }

    private fun applyCoverStyle() {
        val card = binding?.coverImageCard ?: return
        val style = PlayerAppearancePrefs.getCoverStyle(this)
        val density = resources.displayMetrics.density
        val isVinyl = style == PlayerAppearancePrefs.CoverStyle.SPINNING_VINYL
        binding?.vinylSpindleView?.visibility = if (isVinyl) View.VISIBLE else View.GONE

        card.post {
            if (isDestroyed || isFinishing) return@post
            val radiusPx = if (isVinyl) {
                (minOf(card.width, card.height).takeIf { it > 0 } ?: (210 * density).toInt()) / 2f
            } else {
                style.cornerDp * density
            }
            card.radius = radiusPx
            if (!isVinyl) {
                vinylSpinAnimator?.cancel()
                vinylSpinAnimator = null
                card.rotation = 0f
            } else if (MusicPlayerManager.isPlayerPlaying()) {
                ensureVinylSpinning(true)
            }
        }
    }

    private fun ensureVinylSpinning(isPlaying: Boolean) {
        val card = binding?.coverImageCard ?: return
        if (PlayerAppearancePrefs.getCoverStyle(this) != PlayerAppearancePrefs.CoverStyle.SPINNING_VINYL) {
            vinylSpinAnimator?.cancel()
            vinylSpinAnimator = null
            card.rotation = 0f
            return
        }
        val anim = vinylSpinAnimator ?: android.animation.ObjectAnimator.ofFloat(card, View.ROTATION, 0f, 360f).apply {
            duration = 16000L
            repeatCount = android.animation.ValueAnimator.INFINITE
            interpolator = android.view.animation.LinearInterpolator()
            vinylSpinAnimator = this
        }
        if (isPlaying) {
            if (!anim.isStarted) anim.start()
            else if (anim.isPaused) anim.resume()
        } else {
            if (anim.isRunning && !anim.isPaused) anim.pause()
        }
    }

    private fun applyCoverPlaybackMotion(isPlaying: Boolean, immediate: Boolean = false) {
        if (lastCoverScalePlaying == isPlaying && !immediate) return
        lastCoverScalePlaying = isPlaying

        val card = binding?.coverImageCard ?: return
        val fabCard = binding?.PlayPauseIconBg
        val targetScale = if (isPlaying) 1.0f else 0.95f
        val density = resources.displayMetrics.density
        val targetFabRadius = if (isPlaying) 16f * density else 26f * density

        if (immediate) {
            card.scaleX = targetScale
            card.scaleY = targetScale
            fabCard?.radius = targetFabRadius
        } else {
            card.animate()
                .scaleX(targetScale)
                .scaleY(targetScale)
                .setDuration(if (isPlaying) 320L else 260L)
                .setInterpolator(
                    if (isPlaying) android.view.animation.OvershootInterpolator(1.3f)
                    else android.view.animation.DecelerateInterpolator()
                )
                .start()
            fabCard?.let { fc ->
                ValueAnimator.ofFloat(fc.radius, targetFabRadius).apply {
                    duration = 220L
                    addUpdateListener { fc.radius = it.animatedValue as Float }
                    start()
                }
            }
        }
        binding?.ambientMeshView?.setPlaying(isPlaying)
        ensureVinylSpinning(isPlaying)
    }

    private fun showPlayerAppearanceDialog() {
        PlayerAppearancePrefs.showAppearanceDialog(
            context = this,
            onBackdropChanged = {
                updateBackgroundGradientFromBitmap(lastBackdropBitmap, lastGradientCoverUrl.orEmpty())
            },
            onCoverChanged = {
                applyCoverStyle()
            }
        )
    }

    override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
        val binder = service as MyBinder
        musicService = binder.service
        musicService!!.setCallback(this@MusicOverviewActivity)
        Log.i(TAG, "onServiceConnected: ")
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        Log.e(TAG, "onServiceDisconnected: ")
        musicService = null
    }

    private var SHARE_URL = ""

    fun showData() {
        val extras = intent.extras ?: return
        val apiManager = ApiManager(this)
        val ID = extras.getString("id", "")
        ID_FROM_EXTRA = ID
        val fromMiniPlayer = extras.getBoolean("from_mini_player", false)

        if (MusicPlayerManager.currentlyPlayingTrackId == ID || (fromMiniPlayer && MusicPlayerManager.MUSIC_ID == ID)) {
            updateSeekbar()
            if (MusicPlayerManager.isPlayerPlaying()) binding!!.playPauseImage.setImageResource(
                R.drawable.baseline_pause_24
            )
            else binding!!.playPauseImage.setImageResource(R.drawable.play_arrow_24px)
        }

        val isSameSongActive = (MusicPlayerManager.currentlyPlayingTrackId == ID || (fromMiniPlayer && MusicPlayerManager.MUSIC_ID == ID)) &&
            MusicPlayerManager.player != null &&
            !MusicPlayerManager.trackQueue.isNullOrEmpty()

        val shouldClearQueue = !isActivityRecreated && !isSameSongActive && extras.getString("type", "") == "clear"

        val selectionSeq = if (!isActivityRecreated && !fromMiniPlayer && ID.isNotBlank()) {
            when {
                shouldClearQueue -> {
                    intent.removeExtra("type")
                    MusicPlayerManager.beginUserSelection(trackId = ID, queue = listOf(ID), position = 0)
                }
                MusicPlayerManager.trackQueue.isNullOrEmpty() -> {
                    MusicPlayerManager.beginUserSelection(trackId = ID, queue = listOf(ID), position = 0)
                }
                else -> {
                    val existingQueue = MusicPlayerManager.trackQueue!!
                    val curPos = MusicPlayerManager.track_position
                    val matchedPos = if (curPos in existingQueue.indices && existingQueue[curPos] == ID) {
                        curPos
                    } else {
                        existingQueue.indexOf(ID)
                    }
                    if (matchedPos >= 0) {
                        MusicPlayerManager.beginUserSelection(trackId = ID, position = matchedPos)
                    } else {
                        MusicPlayerManager.beginUserSelection(trackId = ID, queue = listOf(ID), position = 0)
                    }
                }
            }
        } else {
            MusicPlayerManager.playbackRequestSeq
        }

        binding?.shuffleIcon?.visibility =
            if ((MusicPlayerManager.trackQueue?.size ?: 0) > 1) View.VISIBLE else View.INVISIBLE

        val requestListener: RequestNetwork.RequestListener =
            object : RequestNetwork.RequestListener {
                override fun onResponse(
                    tag: String?,
                    response: String?,
                    responseHeaders: HashMap<String?, Any?>?
                ) {
                    if (MusicPlayerManager.playbackRequestSeq != selectionSeq || (!fromMiniPlayer && MusicPlayerManager.MUSIC_ID != ID)) {
                        return
                    }
                    val songResponse = runCatching {
                        Gson().fromJson(response, SongResponse::class.java)
                    }.getOrNull()
                    if (songResponse?.success == true) {
                        onSongFetched(songResponse)
                        SharedPreferenceManager.getInstance(this@MusicOverviewActivity)
                            .setSongResponseById(ID, songResponse)
                    } else {
                        val cached = SharedPreferenceManager.getInstance(this@MusicOverviewActivity).getSongResponseById(ID)
                        if (cached != null) {
                            onSongFetched(cached)
                        } else {
                            finish()
                        }
                    }
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    if (MusicPlayerManager.playbackRequestSeq != selectionSeq || (!fromMiniPlayer && MusicPlayerManager.MUSIC_ID != ID)) {
                        return
                    }
                    val cached = SharedPreferenceManager.getInstance(this@MusicOverviewActivity).getSongResponseById(ID)
                    if (cached != null) {
                        onSongFetched(cached)
                    } else {
                        val offlineTrack = TrackDownloader.findDownloadedTrack(this@MusicOverviewActivity, ID)
                        val offlineFile = offlineTrack?.file?.takeIf { it.exists() }
                        if (offlineTrack != null && offlineFile != null) {
                            playOfflineDownloadedTrack(offlineTrack, offlineFile, ID)
                        } else {
                            Toast.makeText(this@MusicOverviewActivity, message ?: "Error loading track", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

        if ((ID.startsWith("http") || ID.startsWith("www")) && ID.contains("jiosaavn.com")) {
            apiManager.retrieveSongByLink(ID, requestListener)
        } else {
            val localTrackFile = TrackDownloader.findDownloadedFile(ID)
            if (localTrackFile != null && localTrackFile.exists()) {
                val downloadedTrack = TrackDownloader.findDownloadedTrack(this, ID)
                if (downloadedTrack != null) {
                    playOfflineDownloadedTrack(downloadedTrack, localTrackFile, ID)
                    return
                }
            }

            val cached = SharedPreferenceManager.getInstance(this@MusicOverviewActivity).getSongResponseById(ID)
            if (cached != null) {
                onSongFetched(cached)
            } else {
                apiManager.retrieveSongById(ID, null, requestListener)
            }
        }
    }

    private fun playOfflineDownloadedTrack(
        downloadedTrack: TrackDownloader.DownloadedTrack,
        localTrackFile: java.io.File,
        trackId: String
    ) {
        val titleText = downloadedTrack.title ?: trackId
        val descText = "${downloadedTrack.artist ?: "Unknown"} | Offline"
        binding!!.title.text = titleText
        binding!!.description.text = descText
        if (downloadedTrack.coverImage != null) {
            binding!!.coverImage.setImageBitmap(downloadedTrack.coverImage)
        }
        updateBackgroundGradientFromBitmap(downloadedTrack.coverImage, "offline:$trackId")
        val fromMiniPlayer = intent.getBooleanExtra("from_mini_player", false)
        val isPlayerActive = MusicPlayerManager.player != null &&
            MusicPlayerManager.player?.playbackState != Player.STATE_IDLE &&
            MusicPlayerManager.player?.playbackState != Player.STATE_ENDED
        val isSameSong = MusicPlayerManager.currentlyPlayingTrackId == trackId

        when {
            fromMiniPlayer || isActivityRecreated -> Unit
            isSameSong && isPlayerActive -> MusicPlayerManager.resumeCurrentSelection()
            else -> {
                MusicPlayerManager.setMusicDetails(null, titleText, descText, trackId)
                MusicPlayerManager.SONG_URL = Uri.fromFile(localTrackFile).toString()
                prepareMediaPLayer()
            }
        }
    }

    private var mSongResponse: SongResponse? = null

    private fun onSongFetched(songResponse: SongResponse, forced: Boolean = false) {
        mSongResponse = songResponse
        MusicPlayerManager.CURRENT_TRACK = mSongResponse
        val song = songResponse.data?.get(0) ?: return
        binding!!.title.text = song.name()
        binding!!.description.text = String.format(
            "%s plays | %s | %s",
            convertPlayCount(song.playCount ?: 0),
            song.year,
            song.copyright
        )
        val image = song.image
        IMAGE_URL = if (!image.isNullOrEmpty()) image[image.size - 1]?.url ?: "" else ""
        SHARE_URL = song.url ?: ""
        if (IMAGE_URL!!.isNotEmpty()) {
            Glide.with(binding!!.coverImage)
                .load(IMAGE_URL)
                .placeholder(R.drawable.baseline_album_24)
                .error(R.drawable.baseline_album_24)
                .into(binding!!.coverImage)
            updateBackgroundGradientFromUrl(IMAGE_URL)
        } else {
            binding!!.coverImage.setImageResource(R.drawable.baseline_album_24)
            updateBackgroundGradientFromUrl(null)
        }
        val downloadUrls = song.downloadUrl

        artistsList = song.artists?.primary?.filterNotNull()?.toMutableList() ?: mutableListOf()

        SONG_URL = MusicPlayerManager.getDownloadUrl(downloadUrls)

        val fromMiniPlayer = intent.getBooleanExtra("from_mini_player", false)
        val isActivelyPlaying = MusicPlayerManager.isPlayerPlaying()
        val isPlayerActive = MusicPlayerManager.player != null &&
                MusicPlayerManager.player?.playbackState != Player.STATE_IDLE &&
                MusicPlayerManager.player?.playbackState != Player.STATE_ENDED
        val isSameSong = MusicPlayerManager.currentlyPlayingTrackId == ID_FROM_EXTRA

        val shouldPlay: Boolean
        if (forced) {
            shouldPlay = true
        } else if (fromMiniPlayer || isActivityRecreated) {
            shouldPlay = false
        } else if (isSameSong && isPlayerActive) {
            MusicPlayerManager.resumeCurrentSelection()
            shouldPlay = false
        } else {
            shouldPlay = true
        }

        if (shouldPlay) {
            MusicPlayerManager.setMusicDetails(
                IMAGE_URL, binding!!.title.text.toString(),
                binding!!.description.text.toString(), ID_FROM_EXTRA
            )
            MusicPlayerManager.SONG_URL = SONG_URL
            prepareMediaPLayer()
        } else {
            val durMs = MusicPlayerManager.getDisplayDurationMs()
            if (durMs > 0L) {
                binding!!.totalDuration.text = convertDuration(durMs)
            }
            if (MusicPlayerManager.isPlayerPlaying()) {
                binding!!.playPauseImage.setImageResource(R.drawable.baseline_pause_24)
            } else {
                binding!!.playPauseImage.setImageResource(R.drawable.play_arrow_24px)
            }
            updateSeekbar()
        }

        updateDownloadButtonUI(song.name())
        fetchLyricsForCurrentSong(song)
        updateLikeIcon()
    }

    private fun currentSongForLike(): SavedLibraries.Library.Songs? {
        val id = MusicPlayerManager.MUSIC_ID ?: ID_FROM_EXTRA
        if (id.isNullOrBlank()) return null
        val track = MusicPlayerManager.CURRENT_TRACK?.data?.firstOrNull { it?.id == id }
            ?: mSongResponse?.data?.firstOrNull { it?.id == id }
            ?: mSongResponse?.data?.firstOrNull()
        val title = track?.name() ?: MusicPlayerManager.MUSIC_TITLE
            ?: binding?.title?.text?.toString()
            ?: return null
        val artist = track?.artists?.all
            ?.mapNotNull { it?.name() }
            ?.distinct()
            ?.joinToString(", ")
            .orEmpty()
            .ifBlank {
                MusicPlayerManager.MUSIC_DESCRIPTION
                    ?: binding?.description?.text?.toString()
                    ?: ""
            }
        val imageUrl = track?.image?.lastOrNull()?.url
            ?: MusicPlayerManager.IMAGE_URL
            ?: IMAGE_URL
            ?: ""
        return SavedLibraries.Library.Songs(id, title, artist, imageUrl)
    }

    private fun updateLikeIcon() {
        val id = MusicPlayerManager.MUSIC_ID ?: ID_FROM_EXTRA
        val isLiked = !id.isNullOrBlank() &&
            SharedPreferenceManager.getInstance(this).isSongLiked(id)
        binding?.likeIcon?.setImageResource(
            if (isLiked) R.drawable.favorite_24px else R.drawable.favorite_outline_24px
        )
        binding?.likeIcon?.imageTintList = ColorStateList.valueOf(
            resources.getColor(if (isLiked) R.color.red else R.color.textMain, null)
        )
        binding?.likeIcon?.contentDescription =
            if (isLiked) "Remove from Liked Songs" else "Like song"
    }

    private fun toggleCurrentSongLike() {
        val song = currentSongForLike() ?: return
        val nowLiked = SharedPreferenceManager.getInstance(this).toggleLikedSong(song)
        updateLikeIcon()
        Snackbar.make(
            binding!!.root,
            if (nowLiked) "Added to Liked Songs" else "Removed from Liked Songs",
            Snackbar.LENGTH_SHORT
        ).show()
    }

    private fun shareCurrentSong() {
        val shareUrl = SHARE_URL.ifBlank {
            mSongResponse?.data?.firstOrNull()?.url.orEmpty()
        }
        if (shareUrl.isBlank()) {
            Toast.makeText(this, "Nothing to share yet", Toast.LENGTH_SHORT).show()
            return
        }
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareUrl)
            type = "text/plain"
        }
        startActivity(sendIntent)
    }

    private fun fetchLyricsForCurrentSong(song: SongResponse.Song) {
        val wasVisible = binding!!.lyricsRecycler.isVisible

        binding!!.lyricsIcon.visibility = View.GONE
        binding!!.lyricsIcon.setColorFilter(resources.getColor(R.color.textSec, null))
        
        // Handle both possible IDs if naming was inconsistent, but we've standardized to lyrics_recycler
        val recView = binding!!.lyricsRecycler
        recView.visibility = View.GONE
        binding!!.coverImageCard.visibility = View.VISIBLE
        
        currentLyricsList = null
        lyricsAdapter = null
        currentLyricsRecyclerView = null
        
        val durationInSecs = (song.duration ?: -1.0).toInt()
        val artistName = if (!song.artists?.primary.isNullOrEmpty()) song.artists.primary[0]?.name() ?: "" else ""
        
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val fetchedLyrics = com.samyak.lrclib.LrcLib.getLyrics(
                    title = song.name(),
                    artist = artistName,
                    duration = durationInSecs
                ).getOrNull()

                withContext(Dispatchers.Main) {
                    if (!fetchedLyrics.isNullOrEmpty()) {
                        val sentencesMap = com.samyak.lrclib.LrcLib.Lyrics(fetchedLyrics).sentences
                        if (!sentencesMap.isNullOrEmpty()) {
                            currentLyricsList = sentencesMap.toList()
                        } else {
                            // Plain unsynced lyrics fallback
                            val lines = fetchedLyrics.lines().filter { it.isNotBlank() }
                            currentLyricsList = lines.mapIndexed { index, line -> Pair(index * 4000L, line) }
                        }
                        if (!currentLyricsList.isNullOrEmpty()) {
                            Log.i(TAG, "Fetched ${currentLyricsList?.size} lyric lines")
                            attachLyricsAdapter(currentLyricsList!!, wasVisible)
                        }
                    } else {
                        Log.i(TAG, "No lyrics found for this song")
                        // Try reading embedded lyrics from local downloaded file if available
                        val localFile = TrackDownloader.findDownloadedFile(song.name())
                        if (localFile != null && localFile.exists()) {
                            runCatching {
                                val audioFile = org.jaudiotagger.audio.AudioFileIO.read(localFile)
                                val tag = audioFile.tag
                                val embeddedLyrics = tag?.getFirst(org.jaudiotagger.tag.FieldKey.LYRICS)
                                if (!embeddedLyrics.isNullOrBlank()) {
                                    val parsed = com.samyak.lrclib.LrcLib.Lyrics(embeddedLyrics).sentences
                                    val list = if (!parsed.isNullOrEmpty()) parsed.toList() else embeddedLyrics.lines().filter { it.isNotBlank() }.mapIndexed { idx, l -> Pair(idx * 4000L, l) }
                                    attachLyricsAdapter(list, wasVisible)
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch lyrics", e)
            }
        }
    }

    private fun attachLyricsAdapter(list: List<Pair<Long, String>>, wasVisible: Boolean) {
        if (list.isEmpty()) return
        val prefs = getSharedPreferences("lyrics_prefs", MODE_PRIVATE)
        lyricsRomanizeEnabled = prefs.getBoolean("lyric_romanize_enabled", false)
        val trackId = MusicPlayerManager.MUSIC_ID.orEmpty()
        currentLyricsOffsetMs = if (trackId.isNotBlank()) {
            prefs.getLong("lyric_offset_$trackId", 0L)
        } else {
            0L
        }

        currentLyricsList = list
        lyricsAdapter = LyricsAdapter(list)
        val rv = binding?.lyricsRecycler ?: return
        rv.itemAnimator = null
        rv.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this@MusicOverviewActivity)
        rv.adapter = lyricsAdapter
        currentLyricsRecyclerView = rv
        binding!!.lyricsIcon.visibility = View.VISIBLE
        if (wasVisible) {
            binding!!.lyricsIcon.imageTintList = ColorStateList.valueOf(resources.getColor(R.color.textMain, null))
            rv.visibility = View.VISIBLE
            binding!!.coverImageCard.visibility = View.GONE
            binding!!.coverArtFrame?.let { frame ->
                frame.layoutParams = frame.layoutParams.apply {
                    height = resources.getDimensionPixelSize(com.intuit.sdp.R.dimen._260sdp)
                }
            }
            MusicPlayerManager.player?.let { p ->
                lyricsAdapter?.updateTime(p.currentPosition, rv, instantSnap = true)
            }
        }
    }

    private fun saveLyricsPrefs(romanize: Boolean? = null, offsetMs: Long? = null) {
        val prefs = getSharedPreferences("lyrics_prefs", MODE_PRIVATE)
        val editor = prefs.edit()
        romanize?.let {
            lyricsRomanizeEnabled = it
            editor.putBoolean("lyric_romanize_enabled", it)
        }
        offsetMs?.let {
            val clamped = it.coerceIn(-10000L, 10000L)
            currentLyricsOffsetMs = clamped
            val trackId = MusicPlayerManager.MUSIC_ID.orEmpty()
            if (trackId.isNotBlank()) {
                editor.putLong("lyric_offset_$trackId", clamped)
            }
        }
        editor.apply()
        lyricsAdapter?.notifyDataSetChanged()
        MusicPlayerManager.player?.let { p ->
            lyricsAdapter?.updateTime(p.currentPosition, currentLyricsRecyclerView, instantSnap = true)
        }
    }

    private fun showLyricsOptionsDialog() {
        val list = currentLyricsList
        if (list.isNullOrEmpty()) {
            Toast.makeText(this, "No lyrics loaded for this track", Toast.LENGTH_SHORT).show()
            return
        }
        val offsetSecLabel = String.format(
            java.util.Locale.US,
            "%+.1fs",
            currentLyricsOffsetMs / 1000.0
        )
        val romanizeLabel = if (lyricsRomanizeEnabled) {
            "Romanize Hinglish: ON (tap to show original)"
        } else {
            "Romanize Hinglish: OFF (tap to transliterate)"
        }

        val items = arrayOf(
            romanizeLabel,
            "Sync Earlier (-0.5s) · Current: $offsetSecLabel",
            "Sync Later (+0.5s) · Current: $offsetSecLabel",
            "Reset Timing Offset (0.0s)",
            "Share Lyric Card Image"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Lyrics Options")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        saveLyricsPrefs(romanize = !lyricsRomanizeEnabled)
                        Toast.makeText(
                            this,
                            if (lyricsRomanizeEnabled) "Hinglish romanization enabled" else "Original script restored",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    1 -> {
                        saveLyricsPrefs(offsetMs = currentLyricsOffsetMs - 500L)
                        Toast.makeText(
                            this,
                            String.format(java.util.Locale.US, "Lyrics offset: %+.1fs", currentLyricsOffsetMs / 1000.0),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    2 -> {
                        saveLyricsPrefs(offsetMs = currentLyricsOffsetMs + 500L)
                        Toast.makeText(
                            this,
                            String.format(java.util.Locale.US, "Lyrics offset: %+.1fs", currentLyricsOffsetMs / 1000.0),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    3 -> {
                        saveLyricsPrefs(offsetMs = 0L)
                        Toast.makeText(this, "Lyrics timing offset reset", Toast.LENGTH_SHORT).show()
                    }
                    4 -> {
                        val anchor = (lyricsAdapter?.activeIndex ?: 0).coerceAtLeast(0)
                        showShareLyricCardDialog(anchor)
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showShareLyricCardDialog(startIndex: Int) {
        val list = currentLyricsList
        if (list.isNullOrEmpty()) return
        val windowStart = startIndex.coerceIn(0, (list.size - 1).coerceAtLeast(0))
        val windowEnd = (windowStart + 5).coerceAtMost(list.size)
        val candidateLines = list.subList(windowStart, windowEnd).map { pair ->
            if (lyricsRomanizeEnabled) LyricsRomanizer.romanize(pair.second) else pair.second
        }
        val checked = BooleanArray(candidateLines.size) { idx -> idx < 2 }

        MaterialAlertDialogBuilder(this)
            .setTitle("Select up to 4 lyric lines")
            .setMultiChoiceItems(candidateLines.toTypedArray(), checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("Share Card") { _, _ ->
                val picked = candidateLines.filterIndexed { idx, _ -> checked[idx] }.take(4)
                if (picked.isEmpty()) {
                    Toast.makeText(this, "Select at least one line", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val title = MusicPlayerManager.MUSIC_TITLE?.takeIf { it.isNotBlank() }
                    ?: binding?.title?.text?.toString().orEmpty()
                val subtitle = MusicPlayerManager.MUSIC_DESCRIPTION?.takeIf { it.isNotBlank() }
                    ?: binding?.description?.text?.toString().orEmpty()
                runCatching {
                    LyricsCardGenerator.generateAndShare(
                        context = this,
                        title = title,
                        subtitle = subtitle,
                        lyricLines = picked,
                        coverBitmap = MusicPlayerManager.cachedBitmap,
                        accentColor = MusicPlayerManager.IMAGE_BG_COLOR
                    )
                }.onFailure { err ->
                    Toast.makeText(this, "Unable to share card: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }



    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val gesturesEnabled = SettingsSharedPrefManager(this).gesturesEnabled
        if (!gesturesEnabled) {
            return super.dispatchTouchEvent(ev)
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = ev.rawX
                touchDownY = ev.rawY

                val seekbar = binding?.seekbar
                if (seekbar != null && seekbar.isShown) {
                    val rect = Rect()
                    seekbar.getGlobalVisibleRect(rect)
                    rect.inset(0, -(16 * resources.displayMetrics.density).toInt())
                    if (rect.contains(ev.rawX.toInt(), ev.rawY.toInt())) {
                        isTouchOverSeekbar = true
                        return super.dispatchTouchEvent(ev)
                    }
                }
                isTouchOverSeekbar = false

                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(ev)
            }

            MotionEvent.ACTION_MOVE -> {
                if (isTouchOverSeekbar) {
                    return super.dispatchTouchEvent(ev)
                }
                velocityTracker?.addMovement(ev)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isTouchOverSeekbar) {
                    isTouchOverSeekbar = false
                    return super.dispatchTouchEvent(ev)
                }

                velocityTracker?.addMovement(ev)
                velocityTracker?.computeCurrentVelocity(1000)
                val velY = velocityTracker?.yVelocity ?: 0f
                val velX = velocityTracker?.xVelocity ?: 0f
                velocityTracker?.recycle()
                velocityTracker = null

                val deltaX = ev.rawX - touchDownX
                val deltaY = ev.rawY - touchDownY
                val absX = kotlin.math.abs(deltaX)
                val absY = kotlin.math.abs(deltaY)
                val swipeThreshold = 80 * resources.displayMetrics.density
                val velocityThreshold = 600f

                // Downward swipe → cleanly minimize player via onBackPressed
                if (deltaY > swipeThreshold && deltaY > absX * 1.5f && (deltaY > 100 || velY > velocityThreshold)) {
                    val lyricsRecycler = binding?.lyricsRecycler
                    val isLyricsVisible = lyricsRecycler?.isVisible == true
                    val canScrollLyricsUp = lyricsRecycler?.canScrollVertically(-1) == true

                    if (!isLyricsVisible || !canScrollLyricsUp) {
                        onBackPressedDispatcher.onBackPressed()
                        return true
                    }
                }

                // Horizontal swipe left → next track
                if (absX > absY * 1.5f && (deltaX < -swipeThreshold || velX < -velocityThreshold)) {
                    binding?.nextIcon?.let { icon ->
                        icon.alpha = 0.4f
                        icon.animate()?.alpha(1f)?.setDuration(200)?.start()
                    }
                    MusicPlayerManager.nextTrack()
                    return true
                }

                // Horizontal swipe right → previous track
                if (absX > absY * 1.5f && (deltaX > swipeThreshold || velX > velocityThreshold)) {
                    binding?.prevIcon?.let { icon ->
                        icon.alpha = 0.4f
                        icon.animate()?.alpha(1f)?.setDuration(200)?.start()
                    }
                    MusicPlayerManager.prevTrack()
                    return true
                }
            }
        }

        return super.dispatchTouchEvent(ev)
    }

    private fun updateDownloadButtonUI(songName: String?, sheetBinding: MusicOverviewMoreInfoBottomSheetBinding? = null) {
        val isDownloaded = TrackDownloader.isAlreadyDownloaded(songName)
        val primaryColor = ThemeManager.getPrimaryColor(this)
        val textMainColor = resources.getColor(R.color.textMain, null)

        if (sheetBinding != null) {
            if (isDownloaded) {
                sheetBinding.download.titleTextView?.text = "Downloaded"
                sheetBinding.download.iconImageView?.setImageResource(R.drawable.round_done_24)
                sheetBinding.download.iconImageView?.imageTintList = ColorStateList.valueOf(primaryColor)
            } else {
                sheetBinding.download.titleTextView?.text = "Download"
                sheetBinding.download.iconImageView?.setImageResource(R.drawable.baseline_download_for_offline_24)
                sheetBinding.download.iconImageView?.imageTintList = ColorStateList.valueOf(textMainColor)
            }
        }
    }

    private fun startDownloadTrack(song: SongResponse.Song, sheetBinding: MusicOverviewMoreInfoBottomSheetBinding? = null) {
        if (TrackDownloader.isAlreadyDownloaded(song.name())) {
            MaterialAlertDialogBuilder(this@MusicOverviewActivity)
                .setTitle("Downloaded Song")
                .setMessage("\"${song.name()}\" is downloaded on this device.")
                .setPositiveButton("Open Downloads") { _, _ ->
                    startActivity(
                        Intent(
                            this@MusicOverviewActivity,
                            DownloadManagerActivity::class.java
                        )
                    )
                }
                .setNegativeButton("Delete Song") { _, _ ->
                    if (TrackDownloader.deleteDownloadedSong(this@MusicOverviewActivity, song.name())) {
                        Toast.makeText(this@MusicOverviewActivity, "Song deleted from device", Toast.LENGTH_SHORT).show()
                        updateDownloadButtonUI(song.name(), sheetBinding)
                    } else {
                        Toast.makeText(this@MusicOverviewActivity, "Failed to delete song", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNeutralButton("Cancel", null)
                .show()
            return
        }

        val progressDialog = ProgressDialog(this@MusicOverviewActivity)
        progressDialog.setMessage("Downloading \"${song.name()}\"...")
        progressDialog.setCancelable(true)
        progressDialog.setCanceledOnTouchOutside(true)
        progressDialog.setButton(DialogInterface.BUTTON_NEGATIVE, "Cancel") { _, _ ->
            TrackDownloader.cancelDownload(this@MusicOverviewActivity)
            Toast.makeText(this@MusicOverviewActivity, "Download cancelled", Toast.LENGTH_SHORT).show()
        }
        progressDialog.setButton(DialogInterface.BUTTON_NEUTRAL, "Download in Background") { dialog, _ ->
            dialog.dismiss()
            Snackbar.make(binding!!.root, "Downloading in background. Check notifications.", Snackbar.LENGTH_LONG)
                .setAction("Cancel") {
                    TrackDownloader.cancelDownload(this@MusicOverviewActivity)
                }.show()
        }
        progressDialog.setOnCancelListener {
            Snackbar.make(binding!!.root, "Downloading in background. Check notifications.", Snackbar.LENGTH_LONG)
                .setAction("Cancel") {
                    TrackDownloader.cancelDownload(this@MusicOverviewActivity)
                }.show()
        }

        TrackDownloader.downloadAndEmbedMetadata(
            this@MusicOverviewActivity,
            song,
            listener = object : TrackDownloadListener {
                override fun onStarted() {
                    if (!isFinishing && !isDestroyed) {
                        progressDialog.show()
                    }
                }

                override fun onFinished() {
                    if (progressDialog.isShowing) {
                        progressDialog.dismiss()
                    }
                    if (TrackDownloader.isAlreadyDownloaded(song.name())) {
                        Toast.makeText(
                            this@MusicOverviewActivity, "Successfully Downloaded.",
                            Toast.LENGTH_SHORT
                        ).show()
                        updateDownloadButtonUI(song.name(), sheetBinding)
                    }
                }

                override fun onError(errorMessage: String?) {
                    if (progressDialog.isShowing) {
                        progressDialog.dismiss()
                    }
                    if (errorMessage != "Cancelled") {
                        Toast.makeText(
                            this@MusicOverviewActivity,
                            "Download error: $errorMessage",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    updateDownloadButtonUI(song.name(), sheetBinding)
                }
            }
        )
    }

    fun backPress(view: View?) {
        view?.let { playIconPopAnimation(it) }
        finish()
    }

    override fun finish() {
        super.finish()
        com.harsh.shah.saavnmp3.utils.IosBackGestureHelper.applyModalCloseTransition(this)
    }

    @OptIn(markerClass = [UnstableApi::class])
    fun prepareMediaPLayer() {
        try {
            MusicPlayerManager.prepareMediaPlayer()

            // Wait until player is actually ready
            val p = MusicPlayerManager.player
            if (p != null && p.duration > 0) {
                binding!!.totalDuration.text = convertDuration(p.duration)
            } else {
                // If duration is not yet available, set a default or retry
                binding!!.totalDuration.text = "00:00"
                // Schedule a retry to get the duration
                Handler(Looper.getMainLooper()).postDelayed({
                    val p2 = MusicPlayerManager.player
                    if (p2 != null && p2.duration > 0) {
                        binding!!.totalDuration.text = convertDuration(p2.duration)
                    }
                }, 500)
            }

            // Set play state
            if (MusicPlayerManager.isPlayerPlaying()) {
                binding!!.playPauseImage.setImageResource(R.drawable.baseline_pause_24)
            } else {
                binding!!.playPauseImage.setImageResource(R.drawable.play_arrow_24px)
            }
            updateSeekbar()

            // Update notification
            // showNotification(BaseApplicationClass.player.isPlaying() ?
            // R.drawable.baseline_pause_24
            // : R.drawable.play_arrow_24px);
            // BaseApplicationClass handles notification updates
        } catch (e: Exception) {
            Log.e(TAG, "Error preparing media player", e)
            Toast.makeText(this, "Error playing track.", Toast.LENGTH_SHORT).show()
        }
    }

    private val runnable = Runnable { this.updateSeekbar() }

    fun updateSeekbar() {
        handler.removeCallbacks(runnable)
        try {
            if (MusicPlayerManager.player == null) {
                Log.e(TAG, "Player is null in updateSeekbar")
                return
            }

            val p = MusicPlayerManager.player ?: return
            
            val duration: Long = MusicPlayerManager.getDisplayDurationMs()
            val currentPosition: Long = MusicPlayerManager.getDisplayPositionMs()
            val isNowPlaying = MusicPlayerManager.isPlayerPlaying()
            binding?.seekbar?.setPlaying(isNowPlaying)
            val desiredPlayIcon = if (isNowPlaying) R.drawable.baseline_pause_24 else R.drawable.play_arrow_24px
            if (lastPlayPauseIconRes != desiredPlayIcon) {
                lastPlayPauseIconRes = desiredPlayIcon
                binding?.playPauseImage?.setImageResource(desiredPlayIcon)
            }

            if (duration > 0) {
                binding!!.totalDuration.text = convertDuration(duration)
                val progress = ((currentPosition.toDouble() / duration.toDouble()) * 1000).toInt().coerceIn(0, 1000)
                binding!!.seekbar.progress = progress
                binding!!.elapsedDuration.text = convertDuration(currentPosition)
                
                lyricsAdapter?.updateTime(currentPosition, currentLyricsRecyclerView)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in updateSeekbar", e)
        }
        handler.postDelayed(runnable, 250)
    }

    private val mHandler = Handler(Looper.getMainLooper())
    private val mUpdateTimeTask = Runnable { this.updateTrackInfo() }

    private fun updateTrackInfo() {
        mHandler.removeCallbacks(mUpdateTimeTask)
        
        // This tick runs every second: only push text when it really changed.
        // setText() restarts the marquee even for whitespace-only differences,
        // which is the "scrolls a few pixels then resets" stutter.
        val currentTitle = binding!!.title.text.toString().trim()
        val newTitle = MusicPlayerManager.MUSIC_TITLE?.trim().orEmpty()
        if (currentTitle != newTitle) {
            binding!!.title.text = MusicPlayerManager.MUSIC_TITLE?.trim()
            updateLikeIcon()

            val currentTrackData = MusicPlayerManager.CURRENT_TRACK?.data?.getOrNull(0)
            if (currentTrackData != null && newTitle.isNotEmpty()) {
                fetchLyricsForCurrentSong(currentTrackData)
            }
        }

        val cleanArtist = MusicPlayerManager.resolveCurrentArtistName()
            .takeIf { it.isNotBlank() && it != "Unknown Artist" }
            ?: MusicPlayerManager.MUSIC_DESCRIPTION?.trim().orEmpty()
        if (binding!!.description.text.toString().trim() != cleanArtist) {
            binding!!.description.text = cleanArtist
        }
        // Same for the cover: Glide re-bind every second re-lays-out the
        // whole pane, so only load when the URL actually changed.
        val newCoverUrl = MusicPlayerManager.IMAGE_URL
        if (!newCoverUrl.isNullOrBlank()) {
            if (lastNowPlayingCoverUrl != newCoverUrl) {
                lastNowPlayingCoverUrl = newCoverUrl
                Glide.with(binding!!.coverImage)
                    .load(newCoverUrl)
                    .placeholder(R.drawable.baseline_album_24)
                    .error(R.drawable.baseline_album_24)
                    .into(binding!!.coverImage)
                updateBackgroundGradientFromUrl(newCoverUrl)
            }
        } else {
            lastNowPlayingCoverUrl = null
            binding!!.coverImage.setImageResource(R.drawable.baseline_album_24)
            updateBackgroundGradientFromUrl(null)
        }
        val p = MusicPlayerManager.player ?: return
        val durMs = MusicPlayerManager.getDisplayDurationMs()
        val curMs = MusicPlayerManager.getDisplayPositionMs()
        if (durMs > 0L) {
            binding!!.seekbar.progress = ((curMs.toDouble() / durMs.toDouble()) * 1000).toInt().coerceIn(0, 1000)
            if (p.duration > 0L) {
                binding!!.seekbar.secondaryProgress = ((p.bufferedPosition.toDouble() / p.duration.toDouble()) * 1000).toInt()
            }
            binding!!.elapsedDuration.text = convertDuration(curMs)

            if (binding!!.totalDuration.text.toString() != convertDuration(durMs)) {
                binding!!.totalDuration.text = convertDuration(durMs)
            }
        }

        // Unconditional drawable swaps every second also re-lay-out the
        // focused play button — only swap on actual state change.
        val isNowPlaying = MusicPlayerManager.isPlayerPlaying()
        val playIconRes =
            if (isNowPlaying) R.drawable.baseline_pause_24 else R.drawable.play_arrow_24px
        if (lastPlayPauseIconRes != playIconRes) {
            lastPlayPauseIconRes = playIconRes
            binding!!.playPauseImage.setImageResource(playIconRes)
        }
        applyCoverPlaybackMotion(isNowPlaying)

        // ((ApplicationClass)getApplicationContext()).showNotification();

        // Update repeat and shuffle button UI
        updateRepeatButtonUI()

        val primaryColor = ThemeManager.getPrimaryColor(this)
        if (p.shuffleModeEnabled) binding!!.shuffleIcon.imageTintList = ColorStateList.valueOf(primaryColor)
        else binding!!.shuffleIcon.imageTintList = ColorStateList.valueOf(resources.getColor(R.color.textSec, null))


        mHandler.postDelayed(mUpdateTimeTask, 1000)
    }

    private fun updateRepeatButtonUI() {
        val tintColor: Int
        val p = MusicPlayerManager.player ?: return
        val repeatMode: Int = p.repeatMode
        val primaryColor = ThemeManager.getPrimaryColor(this)

        when (repeatMode) {
            Player.REPEAT_MODE_ONE -> {
                tintColor = primaryColor
                try {
                    binding!!.repeatIcon.setImageResource(R.drawable.repeat_one_24px)
                } catch (e: Exception) {
                    // Fallback to regular repeat icon if repeat_one_24px isn't available
                    Log.e(TAG, "Error setting repeat_one icon: " + e.message)
                    binding!!.repeatIcon.setImageResource(R.drawable.repeat_24px)
                }
            }

            Player.REPEAT_MODE_ALL -> {
                tintColor = primaryColor
                binding!!.repeatIcon.setImageResource(R.drawable.repeat_24px)
            }

            Player.REPEAT_MODE_OFF -> {
                tintColor = resources.getColor(R.color.textSec, null)
                binding!!.repeatIcon.setImageResource(R.drawable.repeat_24px)
            }

            else -> {
                tintColor = resources.getColor(R.color.textSec, null)
                binding!!.repeatIcon.setImageResource(R.drawable.repeat_24px)
            }
        }

        binding!!.repeatIcon.imageTintList = ColorStateList.valueOf(tintColor)
    }

    override fun nextClicked() {
        Log.i(TAG, "nextClicked called from service")
        try {
            if (MusicPlayerManager.player == null) {
                Log.e(TAG, "Player is null in nextClicked")
                return
            }

            // Update UI to show active button state
            runOnUiThread {
                binding!!.nextIcon.alpha = 0.5f
                binding!!.nextIcon.animate().alpha(1.0f).setDuration(200).start()

                // Update UI
                updateTrackInfo()
                updateSeekbar()

                if (MusicPlayerManager.isPlayerPlaying()) {
                    binding!!.playPauseImage.setImageResource(R.drawable.baseline_pause_24)
                } else {
                    binding!!.playPauseImage.setImageResource(R.drawable.play_arrow_24px)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in nextClicked", e)
        }
    }

    override fun prevClicked() {
        Log.i(TAG, "prevClicked called from service")
        try {
            if (MusicPlayerManager.player == null) {
                Log.e(TAG, "Player is null in prevClicked")
                return
            }

            // Update UI to show active button state
            runOnUiThread {
                binding!!.prevIcon.alpha = 0.5f
                binding!!.prevIcon.animate().alpha(1.0f).setDuration(200).start()

                // Update UI
                updateTrackInfo()
                updateSeekbar()

                if (MusicPlayerManager.isPlayerPlaying()) {
                    binding!!.playPauseImage.setImageResource(R.drawable.baseline_pause_24)
                } else {
                    binding!!.playPauseImage.setImageResource(R.drawable.play_arrow_24px)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in prevClicked", e)
        }
    }

    override fun playClicked() {
        runOnUiThread {
            if (MusicPlayerManager.isPlayerPlaying()) {
                binding?.playPauseImage?.setImageResource(R.drawable.baseline_pause_24)
            } else {
                binding?.playPauseImage?.setImageResource(R.drawable.play_arrow_24px)
            }
            updateSeekbar()
        }
    }

    override fun onProgressChanged(progress: Int) {
    }

    private fun showRecommendationsBottomSheet() {
        val currentSong = mSongResponse?.data?.getOrNull(0)
        if (currentSong == null) {
            Toast.makeText(this, "Song details not loaded yet", Toast.LENGTH_SHORT).show()
            return
        }

        val sheetBinding = RecommendationsBottomSheetBinding.inflate(layoutInflater)
        val tvDialog = com.harsh.shah.saavnmp3.utils.TvFocusHelper
            .showCenteredDialogOrNull(this, sheetBinding.root)
        val bottomSheet = if (tvDialog == null) {
            BottomSheetDialog(this, R.style.MyBottomSheetDialogTheme).apply {
                setContentView(sheetBinding.root)
                com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.extendToBottomEdge(this)
            }
        } else null
        val dismissSheet = { tvDialog?.dismiss() ?: bottomSheet?.dismiss() }

        sheetBinding.recSubtitle.text = "Similar to ${currentSong.name()}"
        sheetBinding.loadingProgress.visibility = View.VISIBLE
        sheetBinding.recRecyclerView.visibility = View.GONE
        sheetBinding.emptyText.visibility = View.GONE
        sheetBinding.playAllBtn.visibility = View.GONE

        RecommendationManager.getRecommendationsForSong(this, currentSong, limit = 15) { recommendations ->
            if (isFinishing || isDestroyed) return@getRecommendationsForSong
            sheetBinding.loadingProgress.visibility = View.GONE

            if (recommendations.isEmpty()) {
                sheetBinding.emptyText.visibility = View.VISIBLE
            } else {
                sheetBinding.recRecyclerView.visibility = View.VISIBLE
                sheetBinding.playAllBtn.visibility = View.VISIBLE

                val adapter = ActivityListSongsItemAdapter(
                    recommendations.toMutableList(),
                    currentSong.image?.lastOrNull()?.url
                )
                sheetBinding.recRecyclerView.adapter = adapter
                com.harsh.shah.saavnmp3.utils.SwipeToQueueHelper.attach(
                    sheetBinding.recRecyclerView
                ) { position ->
                    recommendations.getOrNull(position)?.id
                }

                sheetBinding.playAllBtn.setOnClickListener {
                    MusicPlayerManager.trackQueue?.clear()
                    recommendations.mapNotNull { it.id }.forEach { id ->
                        MusicPlayerManager.trackQueue?.add(id)
                    }
                    if (!MusicPlayerManager.trackQueue.isNullOrEmpty()) {
                        MusicPlayerManager.track_position = 0
                        MusicPlayerManager.MUSIC_ID = MusicPlayerManager.trackQueue!![0]
                        MusicPlayerManager.playTrack()
                    }
                    dismissSheet()
                }
            }
        }

        if (tvDialog != null) {
            tvDialog.show()
        } else {
            bottomSheet!!.show()
        }
    }

    private fun showSleepTimerBottomSheet() {
        val sheetBinding = SleepTimerBottomSheetBinding.inflate(layoutInflater)
        val tvDialog = com.harsh.shah.saavnmp3.utils.TvFocusHelper
            .showCenteredDialogOrNull(this, sheetBinding.root)
        val bottomSheet = if (tvDialog == null) {
            BottomSheetDialog(this, R.style.MyBottomSheetDialogTheme).apply {
                setContentView(sheetBinding.root)
                com.harsh.shah.saavnmp3.utils.ActionMenuSheetHelper.extendToBottomEdge(this)
            }
        } else null

        fun refreshTimerUI() {
            if (SleepTimerManager.isTimerActive) {
                sheetBinding.activeTimerCard.visibility = View.VISIBLE
                sheetBinding.remainingTimeText.text = SleepTimerManager.getFormattedRemainingTime()
            } else {
                sheetBinding.activeTimerCard.visibility = View.GONE
            }
        }

        refreshTimerUI()

        val timerListener = object : SleepTimerManager.SleepTimerListener {
            override fun onTimerTick(remainingSeconds: Long) {
                sheetBinding.remainingTimeText.text = SleepTimerManager.getFormattedRemainingTime()
            }

            override fun onTimerFinished() {
                refreshTimerUI()
            }

            override fun onTimerCancelled() {
                refreshTimerUI()
            }
        }

        SleepTimerManager.addListener(timerListener)
        tvDialog?.setOnDismissListener {
            SleepTimerManager.removeListener(timerListener)
        }
        bottomSheet?.setOnDismissListener {
            SleepTimerManager.removeListener(timerListener)
        }

        sheetBinding.timerOption15.setOnClickListener {
            SleepTimerManager.startTimer(15)
            refreshTimerUI()
        }
        sheetBinding.timerOption30.setOnClickListener {
            SleepTimerManager.startTimer(30)
            refreshTimerUI()
        }
        sheetBinding.timerOption45.setOnClickListener {
            SleepTimerManager.startTimer(45)
            refreshTimerUI()
        }
        sheetBinding.timerOption60.setOnClickListener {
            SleepTimerManager.startTimer(60)
            refreshTimerUI()
        }
        sheetBinding.timerOptionEndOfTrack.setOnClickListener {
            SleepTimerManager.startEndOfTrackTimer()
            refreshTimerUI()
        }

        sheetBinding.btnAdd5.setOnClickListener {
            SleepTimerManager.addMinutes(5)
            refreshTimerUI()
        }

        sheetBinding.btnCancelTimer.setOnClickListener {
            SleepTimerManager.cancelTimer()
            refreshTimerUI()
            Toast.makeText(this, "Sleep timer turned off", Toast.LENGTH_SHORT).show()
        }

        if (tvDialog != null) {
            tvDialog.show()
        } else {
            bottomSheet!!.show()
        }
    }

    private fun showPlaybackSpeedDialog() {
        val speeds = arrayOf("0.5x", "0.75x", "1.0x (Normal)", "1.25x", "1.5x", "2.0x")
        val speedValues = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val currentSpeed = MusicPlayerManager.getPlaybackSpeed()

        var selectedIndex = 2 // default 1.0x
        for (i in speedValues.indices) {
            if (kotlin.math.abs(speedValues[i] - currentSpeed) < 0.05f) {
                selectedIndex = i
                break
            }
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Playback Speed")
            .setSingleChoiceItems(speeds, selectedIndex) { dialog, which ->
                val selectedSpeed = speedValues[which]
                MusicPlayerManager.setPlaybackSpeed(selectedSpeed)
                Toast.makeText(this, "Speed set to ${speeds[which]}", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    @OptIn(UnstableApi::class)
    private fun openEqualizer() {
        EqualizerSheetHelper.show(this) { onTextReady ->
            pendingAutoEqCallback = onTextReady
            runCatching {
                autoEqFileLauncher.launch("text/*")
            }.onFailure {
                pendingAutoEqCallback = null
                Toast.makeText(this, "File picker unavailable; use Paste AutoEQ text", Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        fun convertPlayCount(playCount: Int): String {
            if (playCount < 1000) return playCount.toString() + ""
            if (playCount < 1000000) return (playCount / 1000).toString() + "K"
            return (playCount / 1000000).toString() + "M"
        }

        fun convertDuration(duration: Long): String {
            val safeDuration = duration.coerceAtLeast(0L)
            val hours = (safeDuration / (1000 * 60 * 60)).toInt()
            val minutes = (safeDuration % (1000 * 60 * 60)).toInt() / (1000 * 60)
            val seconds = ((safeDuration % (1000 * 60 * 60)) % (1000 * 60) / 1000).toInt()
            val minStr = if (hours > 0 && minutes < 10) "0$minutes" else "$minutes"
            val secStr = if (seconds < 10) "0$seconds" else "$seconds"
            return if (hours > 0) "$hours:$minStr:$secStr" else "$minStr:$secStr"
        }
    }
}
