package com.harsh.shah.saavnmp3.utils

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Color
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Enables edge-to-edge transparent system bars and applies clean window inset padding so gradients
 * and hero artwork extend seamlessly behind status and gesture bars.
 */
object EdgeToEdgeHelper {

    fun enableTransparentSystemBars(activity: Activity, forceDarkIconsOff: Boolean = false) {
        val window = activity.window ?: return
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        val isNight = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val useLightBars = !isNight && !forceDarkIconsOff

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = useLightBars
        controller.isAppearanceLightNavigationBars = useLightBars
    }

    fun applyTopSystemBarMargin(view: View) {
        val initialTop = (view.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.topMargin ?: 0
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            val lp = v.layoutParams as? android.view.ViewGroup.MarginLayoutParams
            if (lp != null) {
                lp.topMargin = initialTop + top
                v.layoutParams = lp
            }
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    fun applyBottomSystemBarMargin(view: View) {
        val initialBottom = (view.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val lp = v.layoutParams as? android.view.ViewGroup.MarginLayoutParams
            if (lp != null) {
                lp.bottomMargin = initialBottom + bottom
                v.layoutParams = lp
            }
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    fun applyTopSystemBarPadding(view: View) {
        val initialTopPad = view.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.updatePadding(top = initialTopPad + top)
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    fun applyBottomSystemBarPadding(view: View) {
        val initialBottomPad = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.updatePadding(bottom = initialBottomPad + bottom)
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    fun applySystemBarPadding(
        topView: View? = null,
        bottomView: View? = null
    ) {
        topView?.let { tv ->
            val initialTopPad = tv.paddingTop
            ViewCompat.setOnApplyWindowInsetsListener(tv) { v, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
                v.updatePadding(top = initialTopPad + bars.top)
                insets
            }
            ViewCompat.requestApplyInsets(tv)
        }
        bottomView?.let { bv ->
            val initialBottomPad = bv.paddingBottom
            ViewCompat.setOnApplyWindowInsetsListener(bv) { v, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
                v.updatePadding(bottom = initialBottomPad + bars.bottom)
                insets
            }
            ViewCompat.requestApplyInsets(bv)
        }
    }

    fun enableForTabScreen(
        activity: Activity,
        topView: View?,
        bottomNavView: View?
    ) {
        enableTransparentSystemBars(activity)
        if (!TvFocusHelper.isTvDevice(activity)) {
            applySystemBarPadding(topView = topView, bottomView = bottomNavView)
        }
    }
}
