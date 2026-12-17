package com.harsh.shah.saavnmp3.utils

import android.content.Context
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.SongResponse
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries.Library
import com.harsh.shah.saavnmp3.services.AutoBrowseParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * Matches imported external tracks (`title`, `artist`) against Melotune's song search API
 * using bounded concurrency and token-based similarity scoring.
 */
object PlaylistTrackMatcher {

    data class MatchProgress(
        val processed: Int,
        val matched: Int,
        val total: Int,
        val currentTrack: String
    )

    data class MatchResult(
        val matchedSongs: List<Library.Songs>,
        val unmatchedTracks: List<ExternalPlaylistParser.ImportedTrackSeed>
    )

    private const val MIN_MATCH_SCORE = 25

    suspend fun matchTracks(
        context: Context,
        seeds: List<ExternalPlaylistParser.ImportedTrackSeed>,
        onProgress: (MatchProgress) -> Unit
    ): MatchResult = withContext(Dispatchers.IO) {
        val total = seeds.size
        val processedCount = AtomicInteger(0)
        val matchedCount = AtomicInteger(0)
        val semaphore = Semaphore(4)
        val apiManager = ApiManager(context.applicationContext)

        val indexedResults = coroutineScope {
            seeds.mapIndexed { index, seed ->
                async {
                    semaphore.withPermit {
                        ensureActive()
                        val matched = findBestMatch(apiManager, seed)
                        if (matched != null) {
                            matchedCount.incrementAndGet()
                        }
                        val done = processedCount.incrementAndGet()
                        val label = if (seed.artist.isNotBlank()) "${seed.title} — ${seed.artist}" else seed.title
                        withContext(Dispatchers.Main) {
                            onProgress(MatchProgress(done, matchedCount.get(), total, label))
                        }
                        index to matched
                    }
                }
            }.awaitAll()
        }

        val matchedSongs = mutableListOf<Library.Songs>()
        val unmatched = mutableListOf<ExternalPlaylistParser.ImportedTrackSeed>()
        val seenIds = HashSet<String>()

        indexedResults.sortedBy { it.first }.forEach { (idx, song) ->
            if (song != null && !song.id.isNullOrBlank()) {
                if (seenIds.add(song.id)) {
                    matchedSongs.add(song)
                }
            } else {
                unmatched.add(seeds[idx])
            }
        }

        MatchResult(matchedSongs, unmatched)
    }

    private suspend fun findBestMatch(
        apiManager: ApiManager,
        seed: ExternalPlaylistParser.ImportedTrackSeed
    ): Library.Songs? {
        val primaryQuery = if (seed.artist.isNotBlank()) "${seed.title} ${seed.artist}" else seed.title
        val primaryCandidates = searchCandidates(apiManager, primaryQuery)
        pickBestCandidate(seed, primaryCandidates)?.let { return it }

        if (seed.artist.isNotBlank()) {
            val titleOnlyCandidates = searchCandidates(apiManager, seed.title)
            pickBestCandidate(seed, titleOnlyCandidates)?.let { return it }
        }

        // Fallback: strip soundtrack parentheticals / dash suffixes like `(From "...")` or `- Remastered`
        val bareTitle = seed.title
            .replace(Regex("""\s*\([^)]*\)"""), "")
            .replace(Regex("""\s+-\s+(?:from|remaster).*$""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (bareTitle.isNotBlank() && bareTitle != seed.title) {
            val bareQuery = if (seed.artist.isNotBlank()) "$bareTitle ${seed.artist}" else bareTitle
            val bareCandidates = searchCandidates(apiManager, bareQuery)
            pickBestCandidate(seed.copy(title = bareTitle), bareCandidates)?.let { return it }
        }
        return null
    }

    private suspend fun searchCandidates(
        apiManager: ApiManager,
        query: String
    ): List<SongResponse.Song> = suspendCancellableCoroutine { cont ->
        apiManager.searchSongs(query, 0, 5, object : RequestNetwork.RequestListener {
            override fun onResponse(
                tag: String?,
                response: String?,
                responseHeaders: HashMap<String?, Any?>?
            ) {
                if (!cont.isActive) return
                cont.resume(AutoBrowseParser.parseSongs(response))
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                if (cont.isActive) cont.resume(emptyList())
            }
        })
    }

    fun pickBestCandidate(
        seed: ExternalPlaylistParser.ImportedTrackSeed,
        candidates: List<SongResponse.Song>
    ): Library.Songs? {
        if (candidates.isEmpty()) return null
        val scored = candidates.mapNotNull { candidate ->
            val candTitle = candidate.name().trim()
            if (candTitle.isBlank() || candidate.id.isNullOrBlank()) return@mapNotNull null
            val candArtists = candidate.artists?.all
                ?.mapNotNull { it?.name() }
                ?.distinct()
                ?.joinToString(", ")
                .orEmpty()
                .ifBlank {
                    candidate.artists?.primary?.mapNotNull { it?.name() }?.joinToString(", ").orEmpty()
                }
            val score = scoreMatch(seed.title, seed.artist, candTitle, candArtists)
            Triple(candidate, candArtists, score)
        }

        val best = scored.maxByOrNull { it.third } ?: return null
        if (best.third < MIN_MATCH_SCORE) return null

        val song = best.first
        return Library.Songs(
            id = song.id,
            title = song.name(),
            description = best.second.ifBlank { song.album?.name() ?: "" },
            image = song.image?.lastOrNull()?.url ?: ""
        )
    }

    /** Scores `(seedTitle, seedArtist)` similarity against a candidate catalog track `[0..130]`. */
    fun scoreMatch(
        seedTitle: String,
        seedArtist: String,
        candidateTitle: String,
        candidateArtist: String
    ): Int {
        val normSeedTitle = normalizeForMatch(ExternalPlaylistParser.cleanTrackTitle(seedTitle))
        val normCandTitle = normalizeForMatch(ExternalPlaylistParser.cleanTrackTitle(candidateTitle))
        if (normSeedTitle.isBlank() || normCandTitle.isBlank()) return 0

        var score = 0
        when {
            normSeedTitle == normCandTitle -> score += 70
            normCandTitle.contains(normSeedTitle) || normSeedTitle.contains(normCandTitle) -> score += 45
            else -> {
                val seedTokens = normSeedTitle.split(" ").filter { it.length > 1 }.toSet()
                val candTokens = normCandTitle.split(" ").filter { it.length > 1 }.toSet()
                if (seedTokens.isNotEmpty() && candTokens.isNotEmpty()) {
                    val overlap = seedTokens.intersect(candTokens).size
                    score += ((overlap.toFloat() / seedTokens.size.toFloat()) * 42f).toInt()
                }
            }
        }

        if (seedArtist.isNotBlank() && candidateArtist.isNotBlank()) {
            val seedArtistTokens = normalizeForMatch(seedArtist).split(" ").filter { it.length > 1 }.toSet()
            val candArtistTokens = normalizeForMatch(candidateArtist).split(" ").filter { it.length > 1 }.toSet()
            if (seedArtistTokens.isNotEmpty() && candArtistTokens.isNotEmpty()) {
                val overlap = seedArtistTokens.intersect(candArtistTokens).size
                if (overlap > 0) {
                    score += ((overlap.toFloat() / seedArtistTokens.size.toFloat()) * 35f).toInt().coerceAtLeast(15)
                }
            }
        } else if (normSeedTitle == normCandTitle) {
            score += 15
        }

        // Penalize unintended remixes / lofi / karaoke / ringtones when original title didn't ask for them
        val noiseKeywords = listOf("remix", "lofi", "lo-fi", "slowed", "reverb", "karaoke", "instrumental", "ringtone", "8d")
        val seedLower = seedTitle.lowercase()
        val candLower = candidateTitle.lowercase()
        val unwantedVariant = noiseKeywords.any { kw -> candLower.contains(kw) && !seedLower.contains(kw) }
        if (unwantedVariant) score -= 20

        return score
    }

    private fun normalizeForMatch(input: String): String {
        return input.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
