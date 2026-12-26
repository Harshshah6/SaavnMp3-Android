package com.harsh.shah.saavnmp3.utils

import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.harsh.shah.saavnmp3.adapters.DownloadedCollectionAdapter
import com.harsh.shah.saavnmp3.adapters.HorizontalSongsRowAdapter
import com.harsh.shah.saavnmp3.adapters.LibraryBentoHeaderAdapter
import com.harsh.shah.saavnmp3.adapters.SectionHeaderAdapter

/**
 * Attaches a StartSnapHelper so RecyclerView items snap smoothly to the
 * START edge when scrolling stops — like the fluid "magnetic" feel in Apple apps.
 *
 * Uses StartSnapHelper (not LinearSnapHelper) to prevent the first / last item
 * from being clipped when they can't reach the viewport center.
 *
 * Safe to call multiple times; will not attach duplicate helpers.
 */
fun RecyclerView.attachSnapHelper() {
    // Avoid attaching multiple snap helpers
    if (onFlingListener != null) return
    StartSnapHelper().attachToRecyclerView(this)
}

/**
 * Makes section-header rows span the entire grid while letting normal cards
 * keep their configured span count. [adapters] must match the child adapters
 * used by the RecyclerView's ConcatAdapter.
 */
fun GridLayoutManager.applySectionSpanSizes(
    adapters: List<RecyclerView.Adapter<out RecyclerView.ViewHolder>>
) {
    spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
        override fun getSpanSize(position: Int): Int {
            var offset = 0
            for (adapter in adapters) {
                val itemCount = adapter.itemCount
                if (position < offset + itemCount) {
                    return when (adapter) {
                        is SectionHeaderAdapter,
                        is LibraryBentoHeaderAdapter,
                        is DownloadedCollectionAdapter,
                        is HorizontalSongsRowAdapter -> spanCount
                        else -> 1
                    }
                }
                offset += itemCount
            }
            return 1
        }
    }
}

