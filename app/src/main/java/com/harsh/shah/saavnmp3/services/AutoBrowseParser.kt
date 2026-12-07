package com.harsh.shah.saavnmp3.services

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.harsh.shah.saavnmp3.records.SongResponse

/**
 * Android-free parsing of song-list API responses for the Android Auto
 * browse tree. Handles the three shapes the backend returns:
 * `data.results` (search), `data.songs` as a direct array (playlist
 * detail), and `data.songs.results` (artist songs). Anything unparseable
 * yields an empty list so a bad payload blanks one tab instead of the
 * whole car UI. [AutoMediaLibraryService] is the only production caller.
 */
object AutoBrowseParser {
    fun parseSongs(response: String?): List<SongResponse.Song> {
        if (response.isNullOrEmpty()) return emptyList()
        return try {
            val root = JsonParser.parseString(response).asJsonObject
            val dataEl = root.get("data") ?: return emptyList()
            // Not every endpoint wraps its list in an object: /api/trending
            // returns `data` as a bare song array.
            if (dataEl.isJsonArray) {
                val gson = Gson()
                return dataEl.asJsonArray.mapNotNull { el ->
                    try {
                        gson.fromJson(el, SongResponse.Song::class.java)
                    } catch (e: Exception) {
                        null
                    }
                }
            }
            if (!dataEl.isJsonObject) return emptyList()
            val data = dataEl.asJsonObject
            val arr = when {
                data.get("results")?.isJsonArray == true -> data.getAsJsonArray("results")
                data.get("songs")?.isJsonArray == true -> data.getAsJsonArray("songs")
                data.get("songs")?.isJsonObject == true &&
                        data.getAsJsonObject("songs").get("results")?.isJsonArray == true ->
                    data.getAsJsonObject("songs").getAsJsonArray("results")
                else -> null
            }
            val gson = Gson()
            arr?.mapNotNull { el ->
                try {
                    gson.fromJson(el, SongResponse.Song::class.java)
                } catch (e: Exception) {
                    null
                }
            } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }
}
