package com.harsh.shah.saavnmp3.ui.haptics

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Haptic feedback is intentionally disabled across the UI to avoid harsh motor pulses
 * on devices with legacy vibration actuators while keeping call sites clean.
 */
object IosHapticsEngine {
    fun tap(context: Context?, view: View? = null) = Unit
    fun tick(context: Context?, view: View? = null) = Unit
    fun toggle(context: Context?, view: View? = null, enabled: Boolean) = Unit
    fun confirm(context: Context?, view: View? = null) = Unit
    fun reject(context: Context?, view: View? = null) = Unit
    fun longPress(context: Context?, view: View? = null) = Unit
}

@Immutable
class IosHaptics(
    private val context: Context?,
    private val view: View?
) {
    fun tap() = Unit
    fun tick() = Unit
    fun toggle(enabled: Boolean) = Unit
    fun confirm() = Unit
    fun reject() = Unit
    fun longPress() = Unit
}

val LocalIosHaptics = staticCompositionLocalOf<IosHaptics> {
    IosHaptics(null, null)
}

@Composable
fun rememberIosHaptics(): IosHaptics {
    return remember { IosHaptics(null, null) }
}
