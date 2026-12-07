package com.harsh.shah.saavnmp3.records

import com.harsh.shah.saavnmp3.records.SongResponse.Song

/**
 * Response for GET /api/trending?type=song&language=...
 * The API returns a bare array of songs for this type.
 */
data class TrendingSongsResponse(
    val success: Boolean,
    val data: MutableList<Song?>?
)
