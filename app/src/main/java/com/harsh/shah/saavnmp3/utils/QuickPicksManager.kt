package com.harsh.shah.saavnmp3.utils

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Manages user-pinned Quick Picks ("Speed Dial") displayed at the top of the Home screen.
 */
object QuickPicksManager {

    private const val PREF_NAME = "melotune_quick_picks"
    private const val KEY_ITEMS = "pinned_items_json"
    const val MAX_PINNED_ITEMS = 8

    const val TYPE_SONG = "song"
    const val TYPE_ALBUM = "album"
    const val TYPE_PLAYLIST = "playlist"
    const val TYPE_ARTIST = "artist"

    data class QuickPickItem(
        val id: String,
        val title: String,
        val subtitle: String,
        val imageUrl: String,
        val type: String,
        val pinnedAtMs: Long = System.currentTimeMillis()
    )

    private val gson = Gson()
    private val listType = object : TypeToken<List<QuickPickItem>>() {}.type

    fun getAll(context: Context): List<QuickPickItem> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ITEMS, null)
        return parseJson(raw)
    }

    fun isPinned(context: Context, id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        return getAll(context).any { it.id == id }
    }

    /** Toggles pinned state and returns true if the item is now pinned, false if removed. */
    fun togglePin(context: Context, item: QuickPickItem): Boolean {
        val current = getAll(context)
        val (updated, nowPinned) = toggleItemInList(current, item)
        saveAll(context, updated)
        return nowPinned
    }

    fun unpin(context: Context, id: String) {
        val filtered = getAll(context).filterNot { it.id == id }
        saveAll(context, filtered)
    }

    fun replaceAll(context: Context, items: List<QuickPickItem>) {
        saveAll(context, items.distinctBy { it.id }.take(MAX_PINNED_ITEMS))
    }

    private fun saveAll(context: Context, items: List<QuickPickItem>) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, gson.toJson(items))
            .apply()
    }

    internal fun parseJson(raw: String?): List<QuickPickItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            gson.fromJson<List<QuickPickItem>>(raw, listType)
                ?.filter { it.id.isNotBlank() && it.title.isNotBlank() }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    internal fun toggleItemInList(
        existing: List<QuickPickItem>,
        candidate: QuickPickItem
    ): Pair<List<QuickPickItem>, Boolean> {
        if (candidate.id.isBlank()) return existing to false
        val alreadyExists = existing.any { it.id == candidate.id }
        if (alreadyExists) {
            return existing.filterNot { it.id == candidate.id } to false
        }
        val next = listOf(candidate) + existing
        return next.take(MAX_PINNED_ITEMS) to true
    }
}
