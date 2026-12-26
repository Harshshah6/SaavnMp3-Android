package com.harsh.shah.saavnmp3.utils

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.MainActivity
import com.harsh.shah.saavnmp3.activities.SavedLibrariesActivity
import com.harsh.shah.saavnmp3.activities.SearchActivity
import com.harsh.shah.saavnmp3.activities.SettingsActivity

/**
 * Coordinates the Floating Split-Pill navigation dock ([Home · Library · Settings] + [Search])
 * across top-level phone screens. Hidden automatically on Android TV devices.
 */
object BottomNavHelper {

    const val EXTRA_FROM_BOTTOM_NAV = "extra_from_bottom_nav"

    private val settledTabs = java.util.WeakHashMap<AppCompatActivity, Tab>()

    enum class Tab {
        HOME,
        SEARCH,
        LIBRARY,
        SETTINGS
    }

    fun setup(
        activity: AppCompatActivity,
        activeTab: Tab,
        onTabSelected: ((Tab) -> Boolean)? = null,
        onReselected: (() -> Unit)? = null
    ) {
        val container = activity.findViewById<View>(R.id.bottom_nav)
            ?: activity.findViewById<View>(R.id.bottom_nav_container)
            ?: return

        if (TvFocusHelper.isTvDevice(activity)) {
            container.visibility = View.GONE
            return
        }

        container.visibility = View.VISIBLE
        syncSelection(activity, activeTab)

        val entries: List<Pair<Int, Tab>> = listOf(
            R.id.nav_home to Tab.HOME,
            R.id.nav_search to Tab.SEARCH,
            R.id.nav_library to Tab.LIBRARY,
            R.id.nav_settings to Tab.SETTINGS
        )

        settledTabs[activity] = activeTab
        for ((viewId, tab) in entries) {
            activity.findViewById<View>(viewId)?.setOnClickListener {
                if (onTabSelected != null) {
                    val cur = settledTabs[activity] ?: activeTab
                    if (tab == cur) {
                        onReselected?.invoke()
                    } else if (onTabSelected(tab)) {
                        settledTabs[activity] = tab
                    }
                    return@setOnClickListener
                }
                if (tab == activeTab) {
                    onReselected?.invoke()
                    return@setOnClickListener
                }
                navigateToTab(activity, tab)
            }
        }

        attachIosHoldAndDrag(activity, container, { settledTabs[activity] ?: activeTab }) { selectedTab ->
            if (onTabSelected != null) {
                val cur = settledTabs[activity] ?: activeTab
                if (selectedTab == cur) {
                    onReselected?.invoke()
                } else if (onTabSelected(selectedTab)) {
                    settledTabs[activity] = selectedTab
                }
            } else if (selectedTab != activeTab) {
                navigateToTab(activity, selectedTab)
            } else {
                onReselected?.invoke()
            }
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun attachIosHoldAndDrag(
        activity: AppCompatActivity,
        container: View,
        getSettledTab: () -> Tab,
        onSelect: (Tab) -> Unit
    ) {
        val pillGroup = container.findViewById<MaterialCardView>(R.id.nav_pill_group) ?: return
        val orderedTabs = listOf(Tab.HOME, Tab.LIBRARY, Tab.SETTINGS)
        var startRawX = 0f
        var isDragging = false
        var previewTab: Tab? = null
        val touchSlop = android.view.ViewConfiguration.get(activity).scaledTouchSlop
        val loc = IntArray(2)

        val slotIds = listOf(R.id.nav_home, R.id.nav_library, R.id.nav_settings)
        val iconIds = listOf(R.id.nav_home_icon, R.id.nav_library_icon, R.id.nav_settings_icon)

        fun tabAtRawX(rawX: Float): Tab {
            pillGroup.getLocationOnScreen(loc)
            val width = pillGroup.width
            if (width <= 0) return getSettledTab()
            val relX = rawX - loc[0]
            val idx = ((relX / width.toFloat()) * 3f).toInt().coerceIn(0, 2)
            return orderedTabs[idx]
        }

        fun updatePreview(tab: Tab) {
            if (previewTab == tab) return
            previewTab = tab
            syncSelection(activity, tab)
            iconIds.forEachIndexed { idx, iconId ->
                val icon = activity.findViewById<View>(iconId) ?: return@forEachIndexed
                val scale = if (orderedTabs[idx] == tab) 1.12f else 1.0f
                icon.animate().cancel()
                icon.animate().scaleX(scale).scaleY(scale).setDuration(90).start()
            }
        }

        fun resetScale() {
            iconIds.forEach { iconId ->
                activity.findViewById<View>(iconId)?.let { icon ->
                    icon.animate().cancel()
                    icon.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }
            }
        }

        val slotTouchListener = View.OnTouchListener { slotView, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    isDragging = false
                    previewTab = getSettledTab()
                    false
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (!isDragging && kotlin.math.abs(event.rawX - startRawX) > touchSlop) {
                        isDragging = true
                        slotView.isPressed = false
                        slotView.jumpDrawablesToCurrentState()
                        slotView.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    if (isDragging) {
                        updatePreview(tabAtRawX(event.rawX))
                        true
                    } else {
                        false
                    }
                }
                android.view.MotionEvent.ACTION_UP -> {
                    resetScale()
                    if (isDragging) {
                        val chosen = tabAtRawX(event.rawX)
                        isDragging = false
                        previewTab = null
                        if (chosen != getSettledTab()) {
                            onSelect(chosen)
                        } else {
                            syncSelection(activity, getSettledTab())
                        }
                        true
                    } else {
                        previewTab = null
                        false
                    }
                }
                android.view.MotionEvent.ACTION_CANCEL -> {
                    resetScale()
                    if (isDragging) {
                        syncSelection(activity, getSettledTab())
                    }
                    isDragging = false
                    previewTab = null
                    false
                }
                else -> false
            }
        }
        slotIds.forEach { id -> container.findViewById<View>(id)?.setOnTouchListener(slotTouchListener) }
    }

    private fun navigateToTab(activity: AppCompatActivity, tab: Tab) {
        val targetClass: Class<*> = when (tab) {
            Tab.HOME -> MainActivity::class.java
            Tab.SEARCH -> SearchActivity::class.java
            Tab.LIBRARY -> SavedLibrariesActivity::class.java
            Tab.SETTINGS -> SettingsActivity::class.java
        }
        val intent = Intent(activity, targetClass).apply {
            if (targetClass == MainActivity::class.java) {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            } else {
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            putExtra(EXTRA_FROM_BOTTOM_NAV, true)
        }
        activity.startActivity(intent)
        if (activity !is MainActivity && targetClass != MainActivity::class.java) {
            activity.finish()
        }
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(R.anim.tab_fade_in, R.anim.tab_fade_out)
    }

    fun syncSelection(activity: AppCompatActivity, activeTab: Tab) {
        settledTabs[activity] = activeTab
        val container = activity.findViewById<View>(R.id.bottom_nav)
            ?: activity.findViewById<View>(R.id.bottom_nav_container)
            ?: return
        if (TvFocusHelper.isTvDevice(activity)) return

        val primaryColor = ThemeManager.getPrimaryColor(activity)
        val inactiveColor = MaterialColors.getColor(
            container,
            com.google.android.material.R.attr.colorOnSurfaceVariant,
            ContextCompat.getColor(activity, R.color.textSec)
        )
        val rawPillSurface = MaterialColors.getColor(
            container,
            com.google.android.material.R.attr.colorSurfaceContainerHigh,
            ContextCompat.getColor(activity, R.color.surfaceContainerHigh)
        )
        val onSurface = MaterialColors.getColor(
            container,
            com.google.android.material.R.attr.colorOnSurface,
            ContextCompat.getColor(activity, R.color.textMain)
        )
        val pillSurface = ColorUtils.setAlphaComponent(rawPillSurface, 232)
        val glassBorder = ColorUtils.setAlphaComponent(onSurface, 44)
        val activeBgColor = ColorUtils.setAlphaComponent(primaryColor, 48)
        val density = activity.resources.displayMetrics.density

        activity.findViewById<MaterialCardView>(R.id.nav_pill_group)?.apply {
            setCardBackgroundColor(pillSurface)
            strokeColor = glassBorder
            strokeWidth = (0.8f * density).toInt().coerceAtLeast(1)
        }

        val pillTabs = listOf(
            Triple(R.id.nav_home, R.id.nav_home_icon, Tab.HOME),
            Triple(R.id.nav_library, R.id.nav_library_icon, Tab.LIBRARY),
            Triple(R.id.nav_settings, R.id.nav_settings_icon, Tab.SETTINGS)
        )
        for ((slotId, iconId, tab) in pillTabs) {
            val slot = activity.findViewById<View>(slotId)
            val icon = activity.findViewById<ImageView>(iconId)
            val selected = (tab == activeTab)
            slot?.background = if (selected) {
                GradientDrawable().apply {
                    setColor(activeBgColor)
                    cornerRadius = 999f * density
                }
            } else {
                null
            }
            icon?.imageTintList = ColorStateList.valueOf(if (selected) primaryColor else inactiveColor)
        }

        val searchCard = activity.findViewById<MaterialCardView>(R.id.nav_search)
        val searchIcon = activity.findViewById<ImageView>(R.id.nav_search_icon)
        val searchSelected = (activeTab == Tab.SEARCH)
        searchCard?.setCardBackgroundColor(
            if (searchSelected) ColorUtils.blendARGB(pillSurface, primaryColor, 0.24f) else pillSurface
        )
        searchCard?.strokeColor = glassBorder
        searchCard?.strokeWidth = (0.8f * density).toInt().coerceAtLeast(1)
        searchIcon?.imageTintList = ColorStateList.valueOf(
            if (searchSelected) primaryColor else inactiveColor
        )
    }

    fun isLaunchedFromBottomNav(activity: AppCompatActivity): Boolean {
        return activity.intent?.getBooleanExtra(EXTRA_FROM_BOTTOM_NAV, false) == true
    }

    fun detachEmbeddedChrome(fragment: androidx.fragment.app.Fragment, root: View, toolbar: View?) {
        listOf(R.id.mini_player, R.id.bottom_nav, R.id.bottom_nav_container).forEach { id ->
            root.findViewById<View>(id)?.let { child ->
                (child.parent as? android.view.ViewGroup)?.removeView(child)
            }
        }
        root.findViewById<View>(R.id.back_button)?.visibility = View.GONE
        root.findViewById<View>(R.id.search_bar_icon)?.visibility = View.VISIBLE
        if (toolbar is com.google.android.material.appbar.MaterialToolbar) {
            toolbar.navigationIcon = null
        }
        toolbar?.let { EdgeToEdgeHelper.applyTopSystemBarPadding(it) }
    }

    fun hideBackButtonIfBottomTab(activity: AppCompatActivity) {
        if (!isLaunchedFromBottomNav(activity) || TvFocusHelper.isTvDevice(activity)) return
        activity.findViewById<View>(R.id.back_button)?.visibility = View.GONE
        activity.findViewById<View>(R.id.search_bar_icon)?.visibility = View.VISIBLE
        val toolbar = activity.findViewById<View>(R.id.toolbar)
        if (toolbar is com.google.android.material.appbar.MaterialToolbar) {
            toolbar.navigationIcon = null
        }
    }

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
}
