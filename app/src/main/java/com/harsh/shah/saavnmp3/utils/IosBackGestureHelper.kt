package com.harsh.shah.saavnmp3.utils

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.DeepLinkingActivity
import com.harsh.shah.saavnmp3.activities.MainActivity
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import java.lang.ref.WeakReference
import kotlin.math.abs

/**
 * Provides iOS-style interactive back-stack transitions and edge-swipe pop animations:
 * - Works seamlessly with Android 14+ Predictive Back (`OnBackPressedCallback.handleOnBackProgressed`)
 *   when Gesture Navigation is active.
 * - Also supports direct left-edge touch swipe-back (3-button navigation and Android < 14).
 * - Reveals a cached snapshot of the previous back-stack screen underneath with iOS parallax,
 *   dimming scrim, and soft left-edge drop shadow.
 * - Configures matching iOS horizontal push/pop (and modal slide-up/down for MusicOverviewActivity)
 *   window transitions for standard button clicks and non-gesture finishes.
 */
object IosBackGestureHelper {

    private const val MAX_CACHED_SNAPSHOTS = 4
    private const val SNAPSHOT_SCALE = 0.75f
    private const val EDGE_WIDTH_DP = 24f
    private const val SHADOW_WIDTH_DP = 18f
    private const val PARALLAX_OFFSET_RATIO = 0.28f
    private const val MAX_UNDERLAY_DIM_ALPHA = 0.26f
    private const val COMPLETE_PROGRESS_THRESHOLD = 0.32f
    private const val MIN_FLING_VELOCITY_DP = 650f

    private val iosInterpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stackEntries = mutableListOf<StackEntry>()
    private val controllers = mutableMapOf<Int, ActivityBackController>()

    @Volatile
    private var initialized = false

    private data class StackEntry(
        val identity: Int,
        val taskId: Int,
        val activityRef: WeakReference<Activity>,
        var snapshot: Bitmap? = null,
        var snapshotWindowWidth: Int = 0,
        var snapshotWindowHeight: Int = 0
    )

    fun init(application: Application) {
        if (initialized) return
        initialized = true

        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                val identity = System.identityHashCode(activity)
                if (stackEntries.none { it.identity == identity }) {
                    stackEntries.add(StackEntry(identity, activity.taskId, WeakReference(activity)))
                }

                configureActivityTransitions(activity)

                if (activity is ComponentActivity && isSwipeBackEligible(activity)) {
                    val controller = ActivityBackController(activity)
                    controllers[identity] = controller
                    controller.attach()
                }
            }

            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityResumed(activity: Activity) {
                controllers[System.identityHashCode(activity)]?.onResumed()
            }

            override fun onActivityPaused(activity: Activity) {
                if (activity.isFinishing || activity.isDestroyed || activity.isChangingConfigurations) {
                    return
                }
                if (activity is DeepLinkingActivity) {
                    return
                }
                val entry = stackEntries.firstOrNull { it.identity == System.identityHashCode(activity) }
                    ?: return
                captureWindowSnapshot(activity, entry)
            }

            override fun onActivityStopped(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) {
                val identity = System.identityHashCode(activity)
                controllers.remove(identity)?.detach()
                if (!activity.isChangingConfigurations) {
                    stackEntries.removeAll { it.identity == identity || it.activityRef.get() == null }
                }
            }
        })
    }

    /**
     * Applies iOS-style modal close animation for [MusicOverviewActivity] on pre-API 34 devices.
     */
    @Suppress("DEPRECATION")
    fun applyModalCloseTransition(activity: Activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overridePendingTransition(R.anim.ios_modal_bg_in, R.anim.ios_modal_slide_down)
        }
    }

    fun captureSnapshot(activity: Activity) {
        val entry = stackEntries.firstOrNull { it.identity == System.identityHashCode(activity) } ?: return
        captureWindowSnapshot(activity, entry)
    }

    fun getPreviousSnapshot(activity: Activity): Bitmap? {
        return findPreviousEntry(activity)?.snapshot
    }

    fun finishModalWithoutAnimation(activity: Activity) {
        finishWithoutExitAnimation(activity)
    }

    private fun isSwipeBackEligible(activity: Activity): Boolean {
        return activity !is MainActivity &&
            activity !is MusicOverviewActivity &&
            activity !is DeepLinkingActivity
    }

    @Suppress("DEPRECATION")
    private fun configureActivityTransitions(activity: Activity) {
        if (activity is DeepLinkingActivity) return

        if (activity is MusicOverviewActivity) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                activity.overrideActivityTransition(
                    Activity.OVERRIDE_TRANSITION_OPEN,
                    R.anim.ios_modal_slide_up,
                    R.anim.ios_modal_bg_out
                )
                activity.overrideActivityTransition(
                    Activity.OVERRIDE_TRANSITION_CLOSE,
                    R.anim.ios_modal_bg_in,
                    R.anim.ios_modal_slide_down
                )
            } else {
                activity.overridePendingTransition(R.anim.ios_modal_slide_up, R.anim.ios_modal_bg_out)
            }
            return
        }

        if (activity !is MainActivity && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_OPEN,
                R.anim.ios_slide_in_right,
                R.anim.ios_slide_out_left_parallax
            )
            activity.overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_CLOSE,
                R.anim.ios_slide_in_left_parallax,
                R.anim.ios_slide_out_right
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun finishWithoutExitAnimation(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
            activity.finish()
        } else {
            activity.finish()
            activity.overridePendingTransition(0, 0)
        }
    }

    private fun captureWindowSnapshot(activity: Activity, entry: StackEntry) {
        val window = activity.window ?: return
        val decorView = window.decorView
        val w = decorView.width
        val h = decorView.height
        if (w <= 0 || h <= 0 || !decorView.isAttachedToWindow) return

        val bw = (w * SNAPSHOT_SCALE).toInt().coerceAtLeast(1)
        val bh = (h * SNAPSHOT_SCALE).toInt().coerceAtLeast(1)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                PixelCopy.request(
                    window,
                    Rect(0, 0, w, h),
                    bitmap,
                    { result ->
                        if (result == PixelCopy.SUCCESS) {
                            entry.snapshot = bitmap
                            entry.snapshotWindowWidth = w
                            entry.snapshotWindowHeight = h
                            trimOldSnapshots()
                        }
                    },
                    mainHandler
                )
            } catch (_: Throwable) {
                // Window surface might not be ready yet; fallback surface background will be used.
            }
        } else {
            try {
                val bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.scale(SNAPSHOT_SCALE, SNAPSHOT_SCALE)
                decorView.draw(canvas)
                entry.snapshot = bitmap
                entry.snapshotWindowWidth = w
                entry.snapshotWindowHeight = h
                trimOldSnapshots()
            } catch (_: Throwable) {
                // Ignore draw errors during teardown.
            }
        }
    }

    private fun trimOldSnapshots() {
        var count = 0
        for (i in stackEntries.indices.reversed()) {
            val entry = stackEntries[i]
            if (entry.snapshot != null) {
                count++
                if (count > MAX_CACHED_SNAPSHOTS) {
                    entry.snapshot = null
                }
            }
        }
    }

    private fun findPreviousEntry(currentActivity: Activity): StackEntry? {
        val currentId = System.identityHashCode(currentActivity)
        val currentIndex = stackEntries.indexOfLast { it.identity == currentId }
        val searchEnd = if (currentIndex >= 0) currentIndex - 1 else stackEntries.size - 1
        for (i in searchEnd downTo 0) {
            val candidate = stackEntries[i]
            val candidateActivity = candidate.activityRef.get()
            if (candidate.identity != currentId &&
                candidate.taskId == currentActivity.taskId &&
                candidateActivity != null &&
                !candidateActivity.isDestroyed
            ) {
                return candidate
            }
        }
        return null
    }

    private fun resolveSurfaceColor(context: Context): Int {
        val typedValue = TypedValue()
        val theme = context.theme
        if (theme != null &&
            (theme.resolveAttribute(com.google.android.material.R.attr.colorSurface, typedValue, true) ||
                theme.resolveAttribute(android.R.attr.colorBackground, typedValue, true))
        ) {
            if (typedValue.resourceId != 0) {
                return androidx.core.content.ContextCompat.getColor(context, typedValue.resourceId)
            }
            if (typedValue.data != 0) {
                return typedValue.data
            }
        }
        return androidx.core.content.ContextCompat.getColor(context, R.color.background)
    }

    private class ActivityBackController(private val activity: ComponentActivity) {
        private val density = activity.resources.displayMetrics.density
        private val touchSlop = ViewConfiguration.get(activity).scaledTouchSlop
        private val edgeThresholdPx = EDGE_WIDTH_DP * density
        private val shadowWidthPx = (SHADOW_WIDTH_DP * density).toInt().coerceAtLeast(1)
        private val minFlingVelocityPx = MIN_FLING_VELOCITY_DP * density

        private var backCallback: OnBackPressedCallback? = null
        private var windowCallbackAttached = false
        private var activeAnimator: ValueAnimator? = null

        private var predictiveActive = false
        private var predictiveStartX = 0f
        private var predictiveEdge = BackEventCompat.EDGE_LEFT

        private var edgeDown = false
        private var touchDragging = false
        private var downX = 0f
        private var downY = 0f
        private var velocityTracker: VelocityTracker? = null

        private var isCompleting = false
        private var currentProgress = 0f
        private var crossedCommitThreshold = false

        private var contentParent: ViewGroup? = null
        private var foregroundViews: List<View> = emptyList()
        private var foregroundOutlineSaved: List<Pair<ViewOutlineProvider?, Boolean>> = emptyList()
        private var underlayContainer: FrameLayout? = null
        private var dimView: View? = null
        private var shadowView: View? = null

        fun attach() {
            val callback = object : OnBackPressedCallback(!activity.isTaskRoot) {
                override fun handleOnBackStarted(backEvent: BackEventCompat) {
                    if (isCompleting || touchDragging) return
                    cancelAnimator()
                    predictiveActive = true
                    predictiveEdge = backEvent.swipeEdge
                    predictiveStartX = backEvent.touchX
                    beginVisualGesture()
                    val width = contentWidth().coerceAtLeast(1).toFloat()
                    val initialPeek = minOf(0.035f, (12f * density) / width)
                    updateVisualProgress(maxOf(initialPeek, backEvent.progress * 0.25f))
                }

                override fun handleOnBackProgressed(backEvent: BackEventCompat) {
                    if (!predictiveActive || isCompleting) return
                    val width = contentWidth().coerceAtLeast(1).toFloat()
                    val progress = if (predictiveEdge == BackEventCompat.EDGE_LEFT &&
                        backEvent.touchX.isFinite() &&
                        predictiveStartX.isFinite()
                    ) {
                        val effectiveStart = minOf(predictiveStartX, 24f * density)
                        val fingerDelta = (backEvent.touchX - effectiveStart).coerceAtLeast(0f)
                        val ratio = (fingerDelta / width).coerceIn(0f, 1f)
                        maxOf(ratio, backEvent.progress * 0.65f).coerceIn(0f, 1f)
                    } else {
                        backEvent.progress.coerceIn(0f, 1f)
                    }
                    updateVisualProgress(progress)
                }

                override fun handleOnBackCancelled() {
                    if (!predictiveActive || isCompleting) return
                    predictiveActive = false
                    animateCancelBack()
                }

                override fun handleOnBackPressed() {
                    if (isCompleting) return
                    if (predictiveActive) {
                        predictiveActive = false
                        animateCompleteBack()
                    } else {
                        isEnabled = false
                        try {
                            activity.onBackPressedDispatcher.onBackPressed()
                        } finally {
                            if (!activity.isFinishing && !activity.isDestroyed) {
                                isEnabled = !activity.isTaskRoot
                            }
                        }
                    }
                }
            }
            backCallback = callback
            activity.onBackPressedDispatcher.addCallback(activity, callback)

            activity.window?.decorView?.post {
                attachTouchInterceptorIfNeeded()
            }
        }

        fun onResumed() {
            backCallback?.isEnabled = !activity.isTaskRoot
            attachTouchInterceptorIfNeeded()
        }

        fun detach() {
            cancelAnimator()
            velocityTracker?.recycle()
            velocityTracker = null
            cleanupVisualGesture()
            backCallback?.remove()
            backCallback = null
        }

        private fun attachTouchInterceptorIfNeeded() {
            if (windowCallbackAttached || activity.isFinishing || activity.isDestroyed) return
            val window = activity.window ?: return
            val existing = window.callback ?: return
            if (existing is SwipeWindowCallback) {
                windowCallbackAttached = true
                return
            }
            window.callback = SwipeWindowCallback(existing)
            windowCallbackAttached = true
        }

        private fun isRtl(): Boolean {
            return activity.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        }

        private fun contentWidth(): Int {
            val parent = contentParent ?: activity.findViewById<ViewGroup>(android.R.id.content)
            return parent?.width?.takeIf { it > 0 } ?: activity.resources.displayMetrics.widthPixels
        }

        private fun performSubtleTick() = Unit

        private fun beginVisualGesture() {
            if (underlayContainer != null) return
            val parent = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
            if (parent.childCount == 0) return

            crossedCommitThreshold = false
            performSubtleTick()

            contentParent = parent
            foregroundViews = (0 until parent.childCount).map { parent.getChildAt(it) }
            val cornerRadiusPx = 28f * density
            foregroundOutlineSaved = foregroundViews.map { child ->
                val prevProvider = child.outlineProvider
                val prevClip = child.clipToOutline
                child.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusPx)
                    }
                }
                child.clipToOutline = true
                prevProvider to prevClip
            }

            val rtl = isRtl()
            val decorView = activity.window?.decorView
            val decorW = decorView?.width ?: parent.width
            val decorH = decorView?.height ?: parent.height

            val contentLoc = IntArray(2)
            parent.getLocationInWindow(contentLoc)

            val underlay = FrameLayout(activity).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(resolveSurfaceColor(activity))
            }

            val prevEntry = findPreviousEntry(activity)
            val snapshot = prevEntry?.snapshot
            if (snapshot != null && !snapshot.isRecycled && decorW > 0 && decorH > 0) {
                val snapshotIsLand = prevEntry.snapshotWindowWidth >= prevEntry.snapshotWindowHeight
                val currentIsLand = decorW >= decorH
                if (snapshotIsLand == currentIsLand) {
                    val snapshotView = ImageView(activity).apply {
                        layoutParams = FrameLayout.LayoutParams(decorW, decorH)
                        scaleType = ImageView.ScaleType.FIT_XY
                        translationY = -contentLoc[1].toFloat()
                        setImageBitmap(snapshot)
                    }
                    underlay.addView(snapshotView)
                }
            }

            val dim = View(activity).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(0xFF000000.toInt())
                alpha = MAX_UNDERLAY_DIM_ALPHA
            }
            underlay.addView(dim)

            val gradientOrientation = if (rtl) {
                GradientDrawable.Orientation.RIGHT_LEFT
            } else {
                GradientDrawable.Orientation.LEFT_RIGHT
            }
            val shadow = View(activity).apply {
                layoutParams = FrameLayout.LayoutParams(
                    shadowWidthPx,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                background = GradientDrawable(
                    gradientOrientation,
                    intArrayOf(0x00000000, 0x3C000000)
                )
            }

            underlayContainer = underlay
            dimView = dim
            shadowView = shadow

            parent.addView(underlay, 0)
            parent.addView(shadow, 1)
        }

        private fun updateVisualProgress(progress: Float) {
            val parent = contentParent ?: return
            val w = parent.width.toFloat().coerceAtLeast(1f)
            val rtl = isRtl()
            val sign = if (rtl) -1f else 1f

            currentProgress = progress.coerceIn(0f, 1f)
            if (!crossedCommitThreshold && currentProgress >= COMPLETE_PROGRESS_THRESHOLD) {
                crossedCommitThreshold = true
                performSubtleTick()
            } else if (crossedCommitThreshold && currentProgress < COMPLETE_PROGRESS_THRESHOLD - 0.05f) {
                crossedCommitThreshold = false
            }
            val fgTranslation = sign * w * currentProgress

            for (child in foregroundViews) {
                child.translationX = fgTranslation
            }

            underlayContainer?.translationX = -sign * PARALLAX_OFFSET_RATIO * w * (1f - currentProgress)
            dimView?.alpha = MAX_UNDERLAY_DIM_ALPHA * (1f - currentProgress)
            shadowView?.let { shadow ->
                shadow.translationX = if (!rtl) {
                    fgTranslation - shadowWidthPx
                } else {
                    fgTranslation + w
                }
                shadow.alpha = (1f - currentProgress).coerceIn(0f, 1f)
            }
        }

        private fun cleanupVisualGesture() {
            foregroundViews.forEachIndexed { idx, child ->
                child.translationX = 0f
                foregroundOutlineSaved.getOrNull(idx)?.let { (provider, clip) ->
                    child.outlineProvider = provider
                    child.clipToOutline = clip
                }
            }
            foregroundViews = emptyList()
            foregroundOutlineSaved = emptyList()
            crossedCommitThreshold = false

            val parent = contentParent
            if (parent != null) {
                shadowView?.let { parent.removeView(it) }
                underlayContainer?.let { parent.removeView(it) }
            }
            shadowView = null
            dimView = null
            underlayContainer = null
            contentParent = null
            currentProgress = 0f
        }

        private fun cancelAnimator() {
            activeAnimator?.cancel()
            activeAnimator = null
        }

        private fun animateCompleteBack() {
            if (isCompleting) return
            isCompleting = true
            cancelAnimator()

            val start = currentProgress
            if (start >= 0.995f) {
                updateVisualProgress(1f)
                finishWithoutExitAnimation(activity)
                return
            }

            val duration = ((1f - start) * 280L).toLong().coerceIn(110L, 260L)
            activeAnimator = ValueAnimator.ofFloat(start, 1f).apply {
                this.duration = duration
                interpolator = iosInterpolator
                addUpdateListener { updateVisualProgress(it.animatedValue as Float) }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        activeAnimator = null
                        finishWithoutExitAnimation(activity)
                    }
                })
                start()
            }
        }

        private fun animateCancelBack() {
            cancelAnimator()
            val start = currentProgress
            if (start <= 0.005f) {
                cleanupVisualGesture()
                return
            }

            val duration = (start * 240L).toLong().coerceIn(100L, 220L)
            activeAnimator = ValueAnimator.ofFloat(start, 0f).apply {
                this.duration = duration
                interpolator = iosInterpolator
                addUpdateListener { updateVisualProgress(it.animatedValue as Float) }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        activeAnimator = null
                        cleanupVisualGesture()
                    }
                })
                start()
            }
        }

        private fun canChildScrollHorizontally(
            view: View,
            direction: Int,
            rawX: Float,
            rawY: Float
        ): Boolean {
            if (view is ViewGroup) {
                for (i in view.childCount - 1 downTo 0) {
                    val child = view.getChildAt(i)
                    if (child.visibility != View.VISIBLE) continue
                    val loc = IntArray(2)
                    child.getLocationOnScreen(loc)
                    val xInChild = rawX - loc[0]
                    val yInChild = rawY - loc[1]
                    if (xInChild >= 0f && xInChild < child.width &&
                        yInChild >= 0f && yInChild < child.height
                    ) {
                        if (canChildScrollHorizontally(child, direction, rawX, rawY)) {
                            return true
                        }
                    }
                }
            }
            return view.canScrollHorizontally(direction)
        }

        private inner class SwipeWindowCallback(
            private val delegate: Window.Callback
        ) : Window.Callback by delegate {

            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (isCompleting || predictiveActive) {
                    return true
                }

                val rtl = isRtl()
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        edgeDown = false
                        touchDragging = false
                        velocityTracker?.recycle()
                        velocityTracker = null

                        val decorW = activity.window?.decorView?.width ?: 0
                        val nearBackEdge = if (!rtl) {
                            ev.rawX <= edgeThresholdPx
                        } else {
                            decorW > 0 && ev.rawX >= decorW - edgeThresholdPx
                        }

                        if (!activity.isTaskRoot && ev.pointerCount == 1 && nearBackEdge) {
                            edgeDown = true
                            downX = ev.rawX
                            downY = ev.rawY
                            velocityTracker = VelocityTracker.obtain()?.apply { addMovement(ev) }
                        }
                    }

                    MotionEvent.ACTION_MOVE -> {
                        if (touchDragging) {
                            velocityTracker?.addMovement(ev)
                            val delta = if (!rtl) ev.rawX - downX else downX - ev.rawX
                            val w = contentWidth().coerceAtLeast(1).toFloat()
                            updateVisualProgress((delta / w).coerceIn(0f, 1f))
                            return true
                        } else if (edgeDown) {
                            if (ev.pointerCount > 1) {
                                edgeDown = false
                                velocityTracker?.recycle()
                                velocityTracker = null
                            } else {
                                velocityTracker?.addMovement(ev)
                                val dx = if (!rtl) ev.rawX - downX else downX - ev.rawX
                                val dy = abs(ev.rawY - downY)

                                if (dx > touchSlop && dx > dy * 1.4f) {
                                    val scrollDir = if (!rtl) -1 else 1
                                    val decor = activity.window?.decorView
                                    val childScrolls = decor != null &&
                                        canChildScrollHorizontally(decor, scrollDir, ev.rawX, ev.rawY)
                                    if (childScrolls) {
                                        edgeDown = false
                                    } else {
                                        cancelAnimator()
                                        touchDragging = true
                                        beginVisualGesture()

                                        val cancelEvent = MotionEvent.obtain(ev).apply {
                                            action = MotionEvent.ACTION_CANCEL
                                        }
                                        delegate.dispatchTouchEvent(cancelEvent)
                                        cancelEvent.recycle()

                                        val w = contentWidth().coerceAtLeast(1).toFloat()
                                        updateVisualProgress((dx / w).coerceIn(0f, 1f))
                                        return true
                                    }
                                } else if (dy > touchSlop && dy > abs(dx)) {
                                    edgeDown = false
                                }
                            }
                        }
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (touchDragging) {
                            touchDragging = false
                            edgeDown = false
                            velocityTracker?.addMovement(ev)
                            velocityTracker?.computeCurrentVelocity(1000)
                            val rawVx = velocityTracker?.xVelocity ?: 0f
                            val effectiveVx = if (!rtl) rawVx else -rawVx
                            velocityTracker?.recycle()
                            velocityTracker = null

                            val shouldFinish = ev.actionMasked == MotionEvent.ACTION_UP &&
                                (currentProgress >= COMPLETE_PROGRESS_THRESHOLD ||
                                    effectiveVx >= minFlingVelocityPx)
                            if (shouldFinish) {
                                animateCompleteBack()
                            } else {
                                animateCancelBack()
                            }
                            return true
                        } else {
                            edgeDown = false
                            velocityTracker?.recycle()
                            velocityTracker = null
                        }
                    }
                }

                return delegate.dispatchTouchEvent(ev)
            }
        }
    }
}
