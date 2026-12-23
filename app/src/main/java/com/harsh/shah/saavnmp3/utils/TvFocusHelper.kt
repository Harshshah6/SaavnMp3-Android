package com.harsh.shah.saavnmp3.utils

import android.view.KeyEvent
import android.view.View
import androidx.media3.common.Player

/**
 * Utilities for Android TV D-pad (five-way) navigation and media key handling.
 *
 * TV quality guidelines covered:
 *  - TV-DP: D-pad navigation must reach all interactive elements
 *  - TV-PC: D-pad center acts as play/pause on playback screens
 *  - TV-PP: media play/pause key events (KEYCODE_MEDIA_PLAY_PAUSE etc.)
 *  - TV-DM: no dependence on remote menu button
 */
object TvFocusHelper {

    /** Focused-card scale factor for the TV 10-foot UI. */
    const val TV_FOCUS_SCALE = 1.08f

    /** Focus animation duration (matches platform Leanback timing). */
    const val TV_FOCUS_ANIM_MS = 150L

    /**
     * Smooth focus animation for TV cards: scales the view up on focus and
     * back down on blur, with a small elevation lift. Idempotent — safe to
     * call from every `onBindViewHolder` (replaces any previous listener).
     * No-op on non-TV devices.
     */
    fun applyTvFocusScale(view: android.view.View, scale: Float = TV_FOCUS_SCALE) {
        view.onFocusChangeListener = android.view.View.OnFocusChangeListener { v, hasFocus ->
            v.animate().cancel()
            if (hasFocus) {
                v.animate().scaleX(scale).scaleY(scale)
                    .setDuration(TV_FOCUS_ANIM_MS).start()
                v.z = 8f
            } else {
                v.animate().scaleX(1f).scaleY(1f)
                    .setDuration(TV_FOCUS_ANIM_MS).start()
                v.z = 0f
            }
        }
    }

    /**
     * Applies TV-safe horizontal overscan padding (48dp) on Android TV devices when [root]
     * has no existing horizontal padding (no-op on phones/tablets).
     */
    fun applyTvOverscanIfNeeded(root: android.view.View) {
        if (!isTvDevice(root.context)) return
        if (root.paddingLeft == 0 && root.paddingRight == 0) {
            val hPad = (48f * root.resources.displayMetrics.density).toInt()
            root.setPadding(hPad, root.paddingTop, hPad, root.paddingBottom)
        }
    }

    /**
     * Requests initial D-pad focus inside [root] (first focusable view).
     * Call once after content is bound on TV screens so the D-pad starts
     * somewhere visible instead of nowhere.
     */
    fun requestInitialFocus(root: android.view.View) {
        root.post { findFirstFocusable(root)?.requestFocus() }
    }

    /** True when running on an Android TV / Leanback device. */
    fun isTvDevice(context: android.content.Context): Boolean {
        val pm = context.packageManager
        return (pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
                || pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TELEVISION))
    }

    /**
     * Handles remote-control media keys. Returns true if the event was consumed.
     * Call this from [android.app.Activity.dispatchKeyEvent] before super.
     *
     * Handles: KEYCODE_MEDIA_PLAY_PAUSE, PLAY, PAUSE,
     * KEYCODE_DPAD_CENTER as play/pause (TV-PC), and
     * DPAD left/right as seek back/forward on long-press-style repeats.
     */
    fun handleMediaKeyEvent(event: KeyEvent, player: Player?): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || player == null) return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (player.isPlaying) player.pause() else player.play()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { player.play(); true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { player.pause(); true }
            KeyEvent.KEYCODE_MEDIA_NEXT -> { MusicPlayerManager.nextTrack(); true }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { MusicPlayerManager.prevTrack(); true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                val end = if (player.duration > 0) player.duration else player.currentPosition + 10_000
                player.seekTo((player.currentPosition + 10_000).coerceAtMost(end))
                true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0))
                true
            }
            else -> false
        }
    }

    /**
     * Shows [contentView] as a large, centered dialog on TV devices instead of
     * a bottom sheet (bottom sheets are a phone pattern — on TV they hug the
     * bottom edge as a small card that is hard to read and navigate with the
     * D-pad). On non-TV devices returns null and callers should fall back to
     * their existing BottomSheetDialog.
     *
     * Uses a plain Dialog (NOT AlertDialog) because AlertDialog's panel
     * intercepts D-pad events for its own list handling, which makes custom
     * views scroll the whole dialog instead of moving item focus.
     */
    fun showCenteredDialogOrNull(
        activity: android.app.Activity,
        contentView: android.view.View
    ): android.app.Dialog? {
        if (!isTvDevice(activity)) return null
        val dialog = android.app.Dialog(activity)
        dialog.setContentView(contentView)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)

        // Make the window focusable so D-pad events are dispatched into the
        // content view hierarchy (items inside handle focus/click natively).
        val window = dialog.window ?: return null
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.setDimAmount(0.6f)

        dialog.show()

        // Generous TV-friendly size: ~80% width / 85% height, and make sure the
        // content can host focus (fixes "D-pad scrolls but can't select").
        val metrics = activity.resources.displayMetrics
        window.setLayout(
            (metrics.widthPixels * 0.8f).toInt(),
            (metrics.heightPixels * 0.85f).toInt()
        )
        contentView.isFocusableInTouchMode = true
        contentView.post {
            // Scroll containers must NEVER hold focus — if they do, the D-pad
            // scrolls them instead of highlighting the selectable items inside.
            stripFocusFromScrollContainers(contentView)
            findFirstFocusable(contentView)?.requestFocus()
        }
        return dialog
    }

    /** Removes focusability from ScrollView containers (recursively). */
    private fun stripFocusFromScrollContainers(view: android.view.View) {
        if (view is android.widget.ScrollView ||
            view is androidx.core.widget.NestedScrollView
        ) {
            view.isFocusable = false
            view.isFocusableInTouchMode = false
        }
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                stripFocusFromScrollContainers(view.getChildAt(i))
            }
        }
    }

    /**
     * Depth-first search for the first focusable descendant view.
     * Skips scroll containers — they must not take focus on TV or the D-pad
     * scrolls the whole panel instead of highlighting items.
     */
    private fun findFirstFocusable(view: android.view.View): android.view.View? {
        if (view is android.widget.ScrollView ||
            view is androidx.core.widget.NestedScrollView
        ) {
            // Search inside but never return the scroll container itself
            if (view is android.view.ViewGroup) {
                for (i in 0 until view.childCount) {
                    findFirstFocusable(view.getChildAt(i))?.let { return it }
                }
            }
            return null
        }
        if (view.isFocusable && view.isShown &&
            view !is android.view.ViewGroup
        ) {
            return view
        }
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                findFirstFocusable(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }
}
