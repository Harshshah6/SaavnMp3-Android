package com.harsh.shah.saavnmp3.utils

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * Lightweight, zero-jank micro-animation helpers inspired by iOS / Mochy Music.
 * Uses hardware-accelerated ViewPropertyAnimator properties (scaleX, scaleY, alpha, translationY).
 */
object MotionHelper {

    private val pressInterpolator = DecelerateInterpolator(1.6f)
    private val releaseInterpolator = OvershootInterpolator(1.8f)

    /**
     * Attaches a subtle springy press-scale feedback to any clickable view
     * without interfering with its click listener or parent scrolling.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun applyPressScale(view: View, pressedScale: Float = 0.94f) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate()
                        .scaleX(pressedScale)
                        .scaleY(pressedScale)
                        .setDuration(90L)
                        .setInterpolator(pressInterpolator)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(220L)
                        .setInterpolator(releaseInterpolator)
                        .start()
                }
            }
            false
        }
    }

    /**
     * Quick spring pop animation for icon taps (Like, Play/Pause, Shuffle, Repeat, Nav icons).
     */
    fun pop(view: View, peakScale: Float = 1.16f) {
        view.animate().cancel()
        view.animate()
            .scaleX(peakScale)
            .scaleY(peakScale)
            .setDuration(100L)
            .setInterpolator(pressInterpolator)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(200L)
                    .setInterpolator(releaseInterpolator)
                    .start()
            }
            .start()
    }
}
