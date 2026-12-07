package com.harsh.shah.saavnmp3.records

import com.harsh.shah.saavnmp3.utils.TextParserUtil

/**
 * Response for GET /api/charts.
 * Charts are playlists, so the returned id can be opened with /api/playlists.
 */
data class ChartsResponse(
    val success: Boolean,
    val data: MutableList<Chart?>?
) {
    data class Chart(
        val id: String?,
        val name: String?,
        val image: MutableList<GlobalSearch.Image?>?,
        val type: String?,
        val songCount: Int?,
        val url: String?,
        val language: String?
    ) {
        fun name(): String {
            return TextParserUtil.parseHtmlText(name)
        }
    }
}
