package com.harsh.shah.saavnmp3.services

/**
 * Pure gate for Android Auto autoplay-on-connect.
 *
 * Autoplay fires at most once per process: only when the user opted in,
 * no autoplay started yet, the shared player holds no queue (never
 * interrupt phone playback or an active car queue), and nothing is
 * already playing. Plain boolean logic so it runs on the JVM unit-test
 * source set.
 */
object AutoplayPolicy {
    fun shouldAutoplay(
        settingOn: Boolean,
        alreadyStarted: Boolean,
        mediaItemCount: Int,
        isPlaying: Boolean
    ): Boolean =
        settingOn && !alreadyStarted && mediaItemCount == 0 && !isPlaying
}
