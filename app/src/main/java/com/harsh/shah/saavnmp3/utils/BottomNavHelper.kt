package com.harsh.shah.saavnmp3.utils

import android.content.Intent
import android.content.res.ColorStateList
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.color.MaterialColors
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.MainActivity
import com.harsh.shah.saavnmp3.activities.SavedLibrariesActivity
import com.harsh.shah.saavnmp3.activities.SearchActivity
import com.harsh.shah.saavnmp3.activities.SettingsActivity

/**
 * Shared setup and navigation coordinator for the Material 3 bottom navigation bar
 * across top-level phone destinations (Home, Search, Library, Settings).
 */
object BottomNavHelper {

    const val EXTRA_FROM_BOTTOM_NAV = "extra_from_bottom_nav"

    enum class Tab(val menuItemId: Int) {
        HOME(R.id.nav_home),
        SEARCH(R.id.nav_search),
        LIBRARY(R.id.nav_library),
        SETTINGS(R.id.nav_settings)
    }

    /**
     * Binds the bottom navigation bar in [activity] to highlight [activeTab] and switch
     * smoothly between top-level destinations. Hidden automatically on Android TV devices.
     */
    fun setup(
        activity: AppCompatActivity,
        activeTab: Tab,
        onReselected: (() -> Unit)? = null
    ) {
        val container = activity.findViewById<View>(R.id.bottom_nav)
            ?: activity.findViewById<View>(R.id.bottom_nav_container)
        val bottomNav = activity.findViewById<BottomNavigationView>(R.id.bottom_navigation)
            ?: return

        if (TvFocusHelper.isTvDevice(activity)) {
            container?.visibility = View.GONE
            bottomNav.visibility = View.GONE
            return
        }

        container?.visibility = View.VISIBLE
        bottomNav.visibility = View.VISIBLE

        applyDynamicColors(activity, bottomNav)
        syncSelection(activity, activeTab)

        bottomNav.setOnItemSelectedListener { item ->
            if (item.itemId == activeTab.menuItemId) {
                return@setOnItemSelectedListener true
            }
            val targetClass: Class<*> = when (item.itemId) {
                R.id.nav_home -> MainActivity::class.java
                R.id.nav_search -> SearchActivity::class.java
                R.id.nav_library -> SavedLibrariesActivity::class.java
                R.id.nav_settings -> SettingsActivity::class.java
                else -> return@setOnItemSelectedListener false
            }

            bottomNav.findViewById<View>(item.itemId)?.let { MotionHelper.pop(it, 1.12f) }
            val intent = Intent(activity, targetClass).apply {
                if (targetClass == MainActivity::class.java) {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                } else {
                    addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                putExtra(EXTRA_FROM_BOTTOM_NAV, true)
            }
            activity.startActivity(intent)
            if (activity !is MainActivity) {
                activity.finish()
            }
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(R.anim.tab_fade_in, R.anim.tab_fade_out)
            true
        }

        bottomNav.setOnItemReselectedListener { item ->
            if (item.itemId == activeTab.menuItemId) {
                onReselected?.invoke()
            }
        }
    }

    /**
     * Re-applies active tab highlight and theme colors (call in onResume / onNewIntent).
     */
    fun syncSelection(activity: AppCompatActivity, activeTab: Tab) {
        val bottomNav = activity.findViewById<BottomNavigationView>(R.id.bottom_navigation) ?: return
        applyDynamicColors(activity, bottomNav)
        if (bottomNav.selectedItemId != activeTab.menuItemId) {
            bottomNav.menu.findItem(activeTab.menuItemId)?.isChecked = true
        }
    }

    /**
     * Returns true when this activity was reached as a top-level bottom navigation tab.
     */
    fun isLaunchedFromBottomNav(activity: AppCompatActivity): Boolean {
        return activity.intent?.getBooleanExtra(EXTRA_FROM_BOTTOM_NAV, false) == true
    }

    /**
     * Hides the top-left toolbar back button when viewing Search/Library/Settings
     * as top-level tabs via the bottom navigation bar.
     */
    fun hideBackButtonIfBottomTab(activity: AppCompatActivity) {
        if (!isLaunchedFromBottomNav(activity) || TvFocusHelper.isTvDevice(activity)) return
        activity.findViewById<View>(R.id.back_button)?.visibility = View.GONE
        activity.findViewById<View>(R.id.search_bar_icon)?.visibility = View.VISIBLE
        val toolbar = activity.findViewById<View>(R.id.toolbar)
        if (toolbar is com.google.android.material.appbar.MaterialToolbar) {
            toolbar.navigationIcon = null
        }
    }

    /**
     * On non-Home bottom-nav tabs, system Back returns smoothly to Home instead of exiting.
     */
    fun registerTabBackToHome(activity: AppCompatActivity) {
        activity.onBackPressedDispatcher.addCallback(
            activity,
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (isLaunchedFromBottomNav(activity) && !TvFocusHelper.isTvDevice(activity)) {
                        val intent = Intent(activity, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        activity.startActivity(intent)
                        activity.finish()
                        @Suppress("DEPRECATION")
                        activity.overridePendingTransition(R.anim.tab_fade_in, R.anim.tab_fade_out)
                    } else {
                        isEnabled = false
                        try {
                            activity.onBackPressedDispatcher.onBackPressed()
                        } finally {
                            isEnabled = true
                        }
                    }
                }
            }
        )
    }

    private fun applyDynamicColors(activity: AppCompatActivity, bottomNav: BottomNavigationView) {
        val primaryColor = ThemeManager.getPrimaryColor(activity)
        val inactiveColor = MaterialColors.getColor(
            bottomNav,
            com.google.android.material.R.attr.colorOnSurfaceVariant,
            ContextCompat.getColor(activity, R.color.textSec)
        )
        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf()
        )
        val colors = intArrayOf(primaryColor, inactiveColor)
        val tintList = ColorStateList(states, colors)

        bottomNav.itemIconTintList = tintList
        bottomNav.itemTextColor = tintList
        bottomNav.isItemActiveIndicatorEnabled = true
        bottomNav.itemActiveIndicatorColor =
            ColorStateList.valueOf(ColorUtils.setAlphaComponent(primaryColor, 38))
    }
}
