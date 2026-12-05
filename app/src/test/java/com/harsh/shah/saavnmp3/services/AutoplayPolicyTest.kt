package com.harsh.shah.saavnmp3.services

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the autoplay-on-connect gate. Every veto must hold on
 * its own: the car must never startle the driver when the setting is
 * off, when a queue already exists, or when audio already plays.
 */
class AutoplayPolicyTest {

    @Test
    fun shouldAutoplay_whenOptedInFreshAndSilent() {
        assertTrue(AutoplayPolicy.shouldAutoplay(true, false, 0, false))
    }

    @Test
    fun shouldNotAutoplay_whenSettingOff() {
        assertFalse(AutoplayPolicy.shouldAutoplay(false, false, 0, false))
    }

    @Test
    fun shouldNotAutoplay_whenAlreadyStarted() {
        assertFalse(AutoplayPolicy.shouldAutoplay(true, true, 0, false))
    }

    @Test
    fun shouldNotAutoplay_whenQueueExists() {
        assertFalse(AutoplayPolicy.shouldAutoplay(true, false, 3, false))
    }

    @Test
    fun shouldNotAutoplay_whenAlreadyPlaying() {
        assertFalse(AutoplayPolicy.shouldAutoplay(true, false, 0, true))
    }
}
