package com.harsh.shah.saavnmp3.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.utils.customview.BottomSheetItemView

/**
 * Shared Material 3 action menu bottom sheet replacing legacy Android PopupMenus.
 */
object ActionMenuSheetHelper {

    data class ActionItem(
        val title: String,
        val iconRes: Int,
        val isDestructive: Boolean = false,
        val onClick: () -> Unit
    )

    fun show(
        context: Context,
        title: String,
        subtitle: String? = null,
        items: List<ActionItem>
    ) {
        if (items.isEmpty()) return

        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }

        val tvActivity = findActivity(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bottom_sheet_background)
            setPadding(0, dp(10), 0, dp(28))
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val navBottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom
            v.setPadding(0, dp(10), 0, dp(20) + navBottom)
            insets
        }

        // Drag handle
        val handle = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(4)).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            }
            setBackgroundResource(R.drawable.m3_bottom_sheet_drag_handle)
        }
        root.addView(handle)

        // Header
        val headerBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(2), dp(18), dp(10))
        }
        headerBox.addView(TextView(context).apply {
            text = title
            textSize = 18f
            setTextColor(ContextCompat.getColor(context, R.color.textMain))
            typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.avenir_next_bold)
        })
        if (!subtitle.isNullOrBlank()) {
            headerBox.addView(TextView(context).apply {
                text = subtitle
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.textSec))
                typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.avenir_next_regular)
            })
        }
        root.addView(headerBox)

        val tvDialog = tvActivity?.let { TvFocusHelper.showCenteredDialogOrNull(it, root) }
        val bottomSheet = if (tvDialog == null) {
            BottomSheetDialog(context, R.style.MyBottomSheetDialogTheme).apply {
                setContentView(root)
            }
        } else {
            null
        }
        val dismiss = {
            tvDialog?.dismiss()
            bottomSheet?.dismiss()
        }

        val normalColor = ContextCompat.getColor(context, R.color.textMain)
        val dangerColor = ContextCompat.getColor(context, R.color.red)

        val listItems = if (items.size >= 4) {
            val bentoRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(dp(16), dp(2), dp(16), dp(10))
                }
            }
            for (idx in 0 until 2) {
                val action = items[idx]
                val tint = if (action.isDestructive) dangerColor else normalColor
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_tonal_tile)
                    setPadding(dp(12), dp(13), dp(12), dp(13))
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                    ).apply {
                        if (idx == 0) marginEnd = dp(5) else marginStart = dp(5)
                    }
                    setOnClickListener {
                        dismiss()
                        action.onClick()
                    }
                }
                card.addView(android.widget.ImageView(context).apply {
                    setImageResource(action.iconRes)
                    imageTintList = ColorStateList.valueOf(tint)
                    layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                        bottomMargin = dp(6)
                    }
                })
                card.addView(TextView(context).apply {
                    text = action.title
                    textSize = 13f
                    gravity = android.view.Gravity.CENTER
                    setTextColor(tint)
                    typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.avenir_next_bold)
                    maxLines = 1
                })
                bentoRow.addView(card)
            }
            root.addView(bentoRow)
            items.drop(2)
        } else {
            items
        }

        for (action in listItems) {
            val itemView = BottomSheetItemView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                titleTextView?.text = action.title
                val tint = if (action.isDestructive) dangerColor else normalColor
                titleTextView?.setTextColor(tint)
                iconImageView?.setImageResource(action.iconRes)
                iconImageView?.imageTintList = ColorStateList.valueOf(tint)
                setOnClickListener {
                    dismiss()
                    action.onClick()
                }
            }
            root.addView(itemView)
        }

        if (tvDialog != null) tvDialog.show() else {
            bottomSheet?.let { extendToBottomEdge(it) }
            bottomSheet?.show()
        }
    }

    fun extendToBottomEdge(dialog: BottomSheetDialog) {
        dialog.setOnShowListener {
            dialog.window?.let { win ->
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(win, false)
                win.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet) ?: return@setOnShowListener
            sheet.setBackgroundResource(R.drawable.bottom_sheet_background)
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(sheet) { v, insets ->
                val navBottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom
                v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, navBottom)
                insets
            }
        }
    }

    private tailrec fun findActivity(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }
}
