package com.harsh.shah.saavnmp3.services

/**
 * Android Auto seed queries honoring the phone's home language filter.
 *
 * The backend has no language parameter: like the phone home screen, the
 * language is baked into the search text ("Telugu Hits", ...). "All" (or
 * anything blank) keeps the generic seeds. Pure string logic so it runs
 * on the JVM unit-test source set.
 */
object AutoSeeds {
    private val TRENDING_ALL = listOf("Trending Hits", "Top Songs", "Hits")
    private val PLAYLISTS_ALL = listOf("Hits", "Top", "Party", "Love")

    /** Seed queries for the Trending tab, tried in order until one hits. */
    fun trendingSeeds(language: String): List<String> =
        if (isAll(language)) TRENDING_ALL
        else listOf(
            "$language Hits",
            "$language 2026",
            "$language Latest",
            "$language Romantic",
            "$language Top",
            language
        )

    /** Seed queries for the Playlists tab, tried in order until one hits. */
    fun playlistSeeds(language: String): List<String> =
        if (isAll(language)) PLAYLISTS_ALL
        else listOf(
            "$language Hits",
            "Best of $language",
            "$language Top 50",
            language
        )

    private fun isAll(language: String): Boolean =
        language.isBlank() || language.equals("All", ignoreCase = true)
}
