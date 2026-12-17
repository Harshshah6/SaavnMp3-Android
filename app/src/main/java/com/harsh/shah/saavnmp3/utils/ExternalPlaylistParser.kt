package com.harsh.shah.saavnmp3.utils

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URI

/**
 * Pure JVM parser for external playlist links (Spotify, Apple Music, YouTube Music,
 * Amazon Music, generic playlist HTML) as well as CSV, M3U, JSON, and plain-text track lists.
 */
object ExternalPlaylistParser {

    enum class PlaylistSource(val label: String) {
        SPOTIFY("Spotify"),
        APPLE_MUSIC("Apple Music"),
        YOUTUBE_MUSIC("YouTube Music"),
        AMAZON_MUSIC("Amazon Music"),
        CSV_OR_TEXT("Playlist File / Text"),
        GENERIC_URL("Playlist Link")
    }

    data class ImportedTrackSeed(
        val title: String,
        val artist: String = ""
    )

    data class ParsedExternalPlaylist(
        val title: String,
        val source: PlaylistSource,
        val coverUrl: String? = null,
        val tracks: List<ImportedTrackSeed>
    )

    class PlaylistImportBlockedException(message: String) : Exception(message)

    fun extractFirstHttpUrl(input: String): String? {
        val match = Regex("""https?://[^\s<>"'\)]+""", RegexOption.IGNORE_CASE).find(input.trim())
        return match?.value?.trimEnd('.', ',', ';')
    }

    fun detectSource(urlOrText: String): PlaylistSource {
        val url = extractFirstHttpUrl(urlOrText) ?: return PlaylistSource.CSV_OR_TEXT
        val host = runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")
        return when {
            host.contains("spotify.") || host.contains("spoti.fi") -> PlaylistSource.SPOTIFY
            host.contains("music.apple.com") -> PlaylistSource.APPLE_MUSIC
            host.contains("youtube.com") || host.contains("youtu.be") -> PlaylistSource.YOUTUBE_MUSIC
            host.contains("amazon.") || host.contains("amzn.to") -> PlaylistSource.AMAZON_MUSIC
            else -> PlaylistSource.GENERIC_URL
        }
    }

    /** Extracts `(type, id)` such as `("playlist", "37i9dQZF1DXcBWIGoYBM5M")` from a Spotify URL. */
    fun extractSpotifyEntity(url: String): Pair<String, String>? {
        val path = runCatching { URI(url).path.orEmpty() }.getOrDefault("")
        val match = Regex("""/(playlist|album|track)/([A-Za-z0-9]+)""").find(path) ?: return null
        return match.groupValues[1] to match.groupValues[2]
    }

    /** Extracts the `list=` playlist ID from a YouTube / YouTube Music URL. */
    fun extractYouTubePlaylistId(url: String): String? {
        val query = runCatching { URI(url).rawQuery.orEmpty() }.getOrDefault("")
        return query.split("&")
            .firstOrNull { it.startsWith("list=", ignoreCase = true) }
            ?.substringAfter("=")
            ?.takeIf { it.isNotBlank() }
    }

    fun parseHtmlBySource(html: String, url: String, source: PlaylistSource = detectSource(url)): ParsedExternalPlaylist? {
        if (isAntiBotChallengePage(html)) {
            throw PlaylistImportBlockedException(
                "${source.label} blocked automated access (bot/CAPTCHA check). Export or copy the playlist as CSV/text and import it via Paste or Choose File."
            )
        }
        return when (source) {
            PlaylistSource.SPOTIFY -> parseSpotifyHtml(html)
            PlaylistSource.APPLE_MUSIC -> parseAppleMusicHtml(html)
            PlaylistSource.YOUTUBE_MUSIC -> parseYouTubeHtml(html)
            PlaylistSource.AMAZON_MUSIC -> parseAmazonMusicHtml(html)
            else -> parseJsonLdOrMetaHtml(html, source)
        }
    }

    fun isAntiBotChallengePage(html: String): Boolean {
        val lower = html.lowercase()
        return lower.contains("/errors/validatecaptcha") ||
            lower.contains("type the characters you see in this image") ||
            lower.contains("cf-turnstile") ||
            lower.contains("cf-browser-verification") ||
            lower.contains("challenge-platform") ||
            (lower.contains("just a moment...") && lower.contains("cloudflare"))
    }

    fun parseSpotifyHtml(html: String): ParsedExternalPlaylist? {
        // 1. Spotify embed & Next SSR JSON: <script id="__NEXT_DATA__" ...>
        val nextDataRaw = extractScriptById(html, "__NEXT_DATA__")
        if (nextDataRaw != null) {
            runCatching {
                val root = JsonParser.parseString(nextDataRaw).asJsonObject
                val entity = root.getAsJsonObject("props")
                    ?.getAsJsonObject("pageProps")
                    ?.getAsJsonObject("state")
                    ?.getAsJsonObject("data")
                    ?.getAsJsonObject("entity")
                if (entity != null) {
                    val title = entity.optString("name")
                        ?: entity.optString("title")
                        ?: extractOgTitle(html)
                        ?: "Spotify Playlist"
                    val cover = entity.getAsJsonObject("coverArt")
                        ?.getAsJsonArray("sources")
                        ?.firstOrNull()
                        ?.asJsonObjectOrNull()
                        ?.optString("url")
                    val trackList = entity.getAsJsonArray("trackList")
                    if (trackList != null && trackList.size() > 0) {
                        val seeds = trackList.mapNotNull { el ->
                            val obj = el.asJsonObjectOrNull() ?: return@mapNotNull null
                            val t = obj.optString("title")?.trim().orEmpty()
                            val a = obj.optString("subtitle")?.trim().orEmpty()
                            if (t.isNotBlank()) ImportedTrackSeed(cleanTrackTitle(t), cleanArtist(a)) else null
                        }
                        if (seeds.isNotEmpty()) {
                            return ParsedExternalPlaylist(title.trim(), PlaylistSource.SPOTIFY, cover, deduplicateTracks(seeds))
                        }
                    }
                }
            }
        }

        // 2. Legacy/fallback inline Spotify.Entity = {...};
        val entityJson = extractAssignedJsonObject(html, "Spotify.Entity =")
        if (entityJson != null) {
            runCatching {
                val root = JsonParser.parseString(entityJson).asJsonObject
                val title = root.optString("name") ?: extractOgTitle(html) ?: "Spotify Playlist"
                val cover = root.getAsJsonArray("images")?.firstOrNull()?.asJsonObjectOrNull()?.optString("url")
                val items = root.getAsJsonObject("tracks")?.getAsJsonArray("items")
                if (items != null) {
                    val seeds = items.mapNotNull { el ->
                        val trackObj = el.asJsonObjectOrNull()?.getAsJsonObject("track") ?: el.asJsonObjectOrNull() ?: return@mapNotNull null
                        val t = trackObj.optString("name")?.trim().orEmpty()
                        val a = trackObj.getAsJsonArray("artists")
                            ?.mapNotNull { it.asJsonObjectOrNull()?.optString("name") }
                            ?.joinToString(", ")
                            .orEmpty()
                        if (t.isNotBlank()) ImportedTrackSeed(cleanTrackTitle(t), cleanArtist(a)) else null
                    }
                    if (seeds.isNotEmpty()) {
                        return ParsedExternalPlaylist(title.trim(), PlaylistSource.SPOTIFY, cover, deduplicateTracks(seeds))
                    }
                }
            }
        }

        return parseJsonLdOrMetaHtml(html, PlaylistSource.SPOTIFY)
    }

    fun parseAppleMusicHtml(html: String): ParsedExternalPlaylist? {
        // 1. JSON-LD often provides clean MusicPlaylist / MusicAlbum structured tracks
        parseJsonLdOrMetaHtml(html, PlaylistSource.APPLE_MUSIC)?.let { return it }

        // 2. Apple Music serialized-server-data SSR payload
        val serverDataRaw = extractScriptById(html, "serialized-server-data")
        if (serverDataRaw != null) {
            runCatching {
                val root = JsonParser.parseString(serverDataRaw)
                val title = findHeaderTitleInJson(root) ?: extractOgTitle(html) ?: "Apple Music Playlist"
                val cover = findArtworkUrlInJson(root)
                val seeds = mutableListOf<ImportedTrackSeed>()
                collectAppleTracksFromJson(root, seeds)
                val deduped = deduplicateTracks(seeds)
                if (deduped.isNotEmpty()) {
                    return ParsedExternalPlaylist(title.trim(), PlaylistSource.APPLE_MUSIC, cover, deduped)
                }
            }
        }

        return null
    }

    fun parseYouTubeHtml(html: String): ParsedExternalPlaylist? {
        val candidates = mutableListOf<JsonElement>()
        extractAssignedJsonObject(html, "ytInitialData =")?.let { raw ->
            runCatching { candidates.add(JsonParser.parseString(raw)) }
        }
        // YouTube Music sometimes pushes hex/escaped JSON blobs in initialData.push({ ... data: '...' })
        Regex("""initialData\.push\(\{[^}]*?data:\s*'((?:\\'|[^'])*)'""", RegexOption.DOT_MATCHES_ALL)
            .findAll(html)
            .forEach { match ->
                val unescaped = decodeJsString(match.groupValues[1])
                runCatching { candidates.add(JsonParser.parseString(unescaped)) }
            }

        for (root in candidates) {
            val seeds = mutableListOf<ImportedTrackSeed>()
            collectYouTubeTracksFromJson(root, seeds)
            val deduped = deduplicateTracks(seeds)
            if (deduped.isNotEmpty()) {
                val title = findYouTubePlaylistTitle(root)
                    ?: extractOgTitle(html)?.removeSuffix(" - YouTube Music")?.removeSuffix(" - YouTube")
                    ?: "YouTube Music Playlist"
                return ParsedExternalPlaylist(title.trim(), PlaylistSource.YOUTUBE_MUSIC, extractOgImage(html), deduped)
            }
        }

        return parseJsonLdOrMetaHtml(html, PlaylistSource.YOUTUBE_MUSIC)
    }

    fun parseAmazonMusicHtml(html: String): ParsedExternalPlaylist? {
        parseJsonLdOrMetaHtml(html, PlaylistSource.AMAZON_MUSIC)?.let { return it }

        val nextDataRaw = extractScriptById(html, "__NEXT_DATA__")
        if (nextDataRaw != null) {
            runCatching {
                val root = JsonParser.parseString(nextDataRaw)
                val seeds = mutableListOf<ImportedTrackSeed>()
                collectGenericTrackObjectsFromJson(root, seeds)
                val deduped = deduplicateTracks(seeds)
                if (deduped.isNotEmpty()) {
                    val title = extractOgTitle(html) ?: "Amazon Music Playlist"
                    return ParsedExternalPlaylist(title.trim(), PlaylistSource.AMAZON_MUSIC, extractOgImage(html), deduped)
                }
            }
        }
        return null
    }

    fun parseJsonLdOrMetaHtml(html: String, source: PlaylistSource): ParsedExternalPlaylist? {
        val ldBlocks = Regex(
            """<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).findAll(html)

        for (match in ldBlocks) {
            val jsonText = match.groupValues[1].trim()
            val parsed = runCatching { JsonParser.parseString(jsonText) }.getOrNull() ?: continue
            val candidates = if (parsed.isJsonArray) parsed.asJsonArray.toList() else listOf(parsed)
            for (el in candidates) {
                val obj = el.asJsonObjectOrNull() ?: continue
                val type = obj.optString("@type").orEmpty()
                if (type.contains("MusicPlaylist", ignoreCase = true) ||
                    type.contains("MusicAlbum", ignoreCase = true) ||
                    obj.has("track") || obj.has("itemListElement")
                ) {
                    val title = unescapeHtml(obj.optString("name") ?: extractOgTitle(html) ?: "${source.label} Playlist")
                    val cover = obj.optString("image") ?: extractOgImage(html)
                    val trackArr = obj.getAsJsonArray("track") ?: obj.getAsJsonArray("itemListElement")
                    if (trackArr != null && trackArr.size() > 0) {
                        val seeds = trackArr.mapNotNull { itemEl ->
                            val rawItem = itemEl.asJsonObjectOrNull()?.getAsJsonObject("item") ?: itemEl.asJsonObjectOrNull()
                                ?: return@mapNotNull null
                            val t = rawItem.optString("name")?.let { unescapeHtml(it) }?.trim().orEmpty()
                            val artist = extractArtistFromJsonLd(rawItem)
                            if (t.isNotBlank()) ImportedTrackSeed(cleanTrackTitle(t), cleanArtist(artist)) else null
                        }
                        if (seeds.isNotEmpty()) {
                            return ParsedExternalPlaylist(title.trim(), source, cover, deduplicateTracks(seeds))
                        }
                    }
                }
            }
        }

        // Meta music:song tags fallback (Spotify/Apple sometimes include track URLs or titles in meta)
        val metaSongs = parseMetaSongTags(html)
        if (metaSongs.isNotEmpty()) {
            val title = unescapeHtml(extractOgTitle(html) ?: "${source.label} Playlist")
            return ParsedExternalPlaylist(title.trim(), source, extractOgImage(html), deduplicateTracks(metaSongs))
        }

        return null
    }

    /**
     * Parses CSV (Exportify / TuneMyMusic / Soundiiz), M3U/M3U8, JSON playlist arrays, or
     * plain-text song lists (`1. Song - Artist`, `Artist - Song`, `Song by Artist`, or song titles).
     */
    fun parseStructuredTextOrCsv(rawText: String, suggestedTitle: String? = null): ParsedExternalPlaylist? {
        val text = rawText.removePrefix("\uFEFF").trim()
        if (text.isBlank()) return null

        // 1. JSON array or object
        if (text.startsWith("{") || text.startsWith("[")) {
            parseGenericPlaylistJson(text, suggestedTitle)?.let { return it }
        }

        // 2. M3U / M3U8 playlist format
        if (text.lineSequence().any { it.trimStart().startsWith("#EXTM3U") || it.trimStart().startsWith("#EXTINF:") }) {
            parseM3u(text, suggestedTitle)?.let { return it }
        }

        // 3. CSV (Exportify, TuneMyMusic, Soundiiz, etc.)
        val nonEmptyLines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (nonEmptyLines.isEmpty()) return null
        if (looksLikeCsv(nonEmptyLines)) {
            parseCsv(nonEmptyLines, suggestedTitle)?.let { return it }
        }

        // 4. Plain-text line-by-line track list
        val plainSeeds = nonEmptyLines.mapNotNull { line ->
            parsePlainTextLine(line)
        }
        val deduped = deduplicateTracks(plainSeeds)
        if (deduped.isEmpty()) return null
        val playlistName = suggestedTitle?.takeIf { it.isNotBlank() } ?: "Imported Playlist"
        return ParsedExternalPlaylist(playlistName, PlaylistSource.CSV_OR_TEXT, null, deduped)
    }

    private fun parseGenericPlaylistJson(text: String, suggestedTitle: String?): ParsedExternalPlaylist? {
        return runCatching {
            val el = JsonParser.parseString(text)
            val title = if (el.isJsonObject) {
                el.asJsonObject.optString("name")
                    ?: el.asJsonObject.optString("title")
                    ?: suggestedTitle
                    ?: "Imported Playlist"
            } else {
                suggestedTitle ?: "Imported Playlist"
            }
            val seeds = mutableListOf<ImportedTrackSeed>()
            collectGenericTrackObjectsFromJson(el, seeds)
            val deduped = deduplicateTracks(seeds)
            if (deduped.isNotEmpty()) ParsedExternalPlaylist(title, PlaylistSource.CSV_OR_TEXT, null, deduped) else null
        }.getOrNull()
    }

    private fun parseM3u(text: String, suggestedTitle: String?): ParsedExternalPlaylist? {
        var title = suggestedTitle ?: "Imported Playlist"
        val seeds = mutableListOf<ImportedTrackSeed>()
        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.startsWith("#PLAYLIST:", ignoreCase = true)) {
                val pTitle = line.substringAfter(":").trim()
                if (pTitle.isNotBlank()) title = pTitle
            } else if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val payload = line.substringAfter(",", "").trim()
                if (payload.isNotBlank()) {
                    seeds.add(splitArtistDashTitle(payload, assumeArtistFirst = true))
                }
            }
        }
        val deduped = deduplicateTracks(seeds)
        return if (deduped.isNotEmpty()) ParsedExternalPlaylist(title, PlaylistSource.CSV_OR_TEXT, null, deduped) else null
    }

    private fun looksLikeCsv(lines: List<String>): Boolean {
        if (lines.size < 2) return false
        val firstLower = lines[0].lowercase()
        val hasComma = firstLower.contains(",")
        val headerKeywords = listOf("track", "title", "song", "name", "artist")
        return hasComma && headerKeywords.any { firstLower.contains(it) }
    }

    private fun parseCsv(lines: List<String>, suggestedTitle: String?): ParsedExternalPlaylist? {
        val headers = parseCsvRow(lines[0]).map { it.trim().lowercase() }
        val titleCol = headers.indexOfFirst { h ->
            h in setOf("track name", "track", "song name", "song", "title", "name", "track_name")
        }.takeIf { it >= 0 }
            ?: headers.indexOfFirst { it.contains("track") || it.contains("title") || it.contains("song") }

        val artistCol = headers.indexOfFirst { h ->
            h in setOf("artist name(s)", "artist names", "artist name", "artist(s)", "artists", "artist", "artist_name", "author")
        }.takeIf { it >= 0 }
            ?: headers.indexOfFirst { it.contains("artist") }

        if (titleCol < 0) return null

        val seeds = mutableListOf<ImportedTrackSeed>()
        for (i in 1 until lines.size) {
            val cols = parseCsvRow(lines[i])
            val rawTitle = cols.getOrNull(titleCol)?.trim().orEmpty()
            if (rawTitle.isBlank()) continue
            val rawArtist = if (artistCol >= 0) cols.getOrNull(artistCol)?.trim().orEmpty() else ""
            // Exportify uses `;` between multiple artists
            val normalizedArtist = rawArtist.replace(';', ',')
            seeds.add(ImportedTrackSeed(cleanTrackTitle(rawTitle), cleanArtist(normalizedArtist)))
        }
        val deduped = deduplicateTracks(seeds)
        if (deduped.isEmpty()) return null
        return ParsedExternalPlaylist(
            suggestedTitle?.takeIf { it.isNotBlank() } ?: "Imported Playlist",
            PlaylistSource.CSV_OR_TEXT,
            null,
            deduped
        )
    }

    internal fun parseCsvRow(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun parsePlainTextLine(rawLine: String): ImportedTrackSeed? {
        var line = rawLine.trim()
        if (line.isBlank() || line.startsWith("#")) return null
        if (line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true)) {
            return null
        }
        // Strip leading numbering/bullets like "1. ", "12) ", "• ", "- "
        line = line.replace(Regex("""^(?:\d+[.)]\s*|[-•*]\s+)"""), "").trim()
        if (line.isBlank()) return null

        val dashSplit = splitArtistDashTitle(line, assumeArtistFirst = false)
        if (dashSplit.artist.isNotBlank()) return dashSplit

        // Check "Song by Artist"
        val byMatch = Regex("""^(.+?)\s+by\s+(.+)$""", RegexOption.IGNORE_CASE).find(line)
        if (byMatch != null) {
            val t = cleanTrackTitle(byMatch.groupValues[1])
            val a = cleanArtist(byMatch.groupValues[2])
            if (t.isNotBlank()) return ImportedTrackSeed(t, a)
        }

        return ImportedTrackSeed(cleanTrackTitle(line), "")
    }

    private fun splitArtistDashTitle(line: String, assumeArtistFirst: Boolean): ImportedTrackSeed {
        val sepMatch = Regex("""\s+[–—-]\s+""").find(line)
        if (sepMatch != null) {
            val left = line.substring(0, sepMatch.range.first).trim()
            val right = line.substring(sepMatch.range.last + 1).trim()
            if (left.isNotBlank() && right.isNotBlank()) {
                return if (assumeArtistFirst) {
                    ImportedTrackSeed(cleanTrackTitle(right), cleanArtist(left))
                } else {
                    ImportedTrackSeed(cleanTrackTitle(left), cleanArtist(right))
                }
            }
        }
        return ImportedTrackSeed(cleanTrackTitle(line), "")
    }

    /** Removes noisy video/remaster tags so catalog search hits accurately. */
    fun cleanTrackTitle(raw: String): String {
        var s = unescapeHtml(raw).trim()
        s = s.replace(
            Regex("""\s*[\(\[](?:official\s*(?:music\s*)?(?:video|audio|lyric\s*video|visualizer)|lyrics?|hd|4k|full\s*song|audio|video\s*song|remastered(?:\s*\d{4})?)[\)\]]""", RegexOption.IGNORE_CASE),
            ""
        )
        s = s.replace(Regex("""\s*[\(\[](?:feat\.?|ft\.?|featuring)\s+[^\)\]]+[\)\]]""", RegexOption.IGNORE_CASE), "")
        return s.replace(Regex("""\s+"""), " ").trim()
    }

    fun cleanArtist(raw: String): String {
        var s = unescapeHtml(raw).trim()
        s = s.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("""VEVO$"""), "")
        return s.replace(Regex("""\s+"""), " ").trim()
    }

    private fun deduplicateTracks(tracks: List<ImportedTrackSeed>): List<ImportedTrackSeed> {
        val seen = HashSet<String>()
        val result = ArrayList<ImportedTrackSeed>(tracks.size)
        for (track in tracks) {
            if (track.title.isBlank()) continue
            val key = "${track.title.lowercase()}|${track.artist.lowercase()}"
            if (seen.add(key)) {
                result.add(track)
            }
        }
        return result
    }

    // ---------- HTML / JSON extraction helpers ----------

    private fun extractScriptById(html: String, id: String): String? {
        val pattern = Regex(
            """<script[^>]*id=["']$id["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return pattern.find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun extractAssignedJsonObject(html: String, prefix: String): String? {
        val idx = html.indexOf(prefix)
        if (idx < 0) return null
        val start = html.indexOf('{', idx + prefix.length)
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escape = false
        for (i in start until html.length) {
            val ch = html[i]
            if (escape) {
                escape = false
                continue
            }
            if (ch == '\\' && inString) {
                escape = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) return html.substring(start, i + 1)
                }
            }
        }
        return null
    }

    private fun extractOgTitle(html: String): String? {
        val meta = Regex(
            """<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)
            ?: Regex(
                """<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:title["']""",
                RegexOption.IGNORE_CASE
            ).find(html)?.groupValues?.getOrNull(1)
            ?: Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.getOrNull(1)
        return meta?.let { unescapeHtml(it).trim() }?.takeIf { it.isNotBlank() }
    }

    private fun extractOgImage(html: String): String? {
        return Regex(
            """<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)
            ?: Regex(
                """<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']""",
                RegexOption.IGNORE_CASE
            ).find(html)?.groupValues?.getOrNull(1)
    }

    private fun parseMetaSongTags(html: String): List<ImportedTrackSeed> {
        val results = mutableListOf<ImportedTrackSeed>()
        val titleMeta = Regex(
            """<meta[^>]+(?:name|property)=["'](?:twitter:)?audio:title["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        titleMeta.findAll(html).forEach { m ->
            val t = cleanTrackTitle(m.groupValues[1])
            if (t.isNotBlank()) results.add(ImportedTrackSeed(t, ""))
        }
        return results
    }

    private fun collectAppleTracksFromJson(el: JsonElement, out: MutableList<ImportedTrackSeed>) {
        when {
            el.isJsonArray -> el.asJsonArray.forEach { collectAppleTracksFromJson(it, out) }
            el.isJsonObject -> {
                val obj = el.asJsonObject
                val isTrackItem = (obj.has("title") || obj.has("songName")) &&
                    (obj.has("subtitleLinks") || obj.has("artistName") || obj.has("duration"))
                if (isTrackItem) {
                    val t = obj.optString("title") ?: obj.optString("songName")
                    val artist = obj.getAsJsonArray("subtitleLinks")
                        ?.mapNotNull { it.asJsonObjectOrNull()?.optString("title") }
                        ?.joinToString(", ")
                        ?.takeIf { it.isNotBlank() }
                        ?: obj.optString("artistName").orEmpty()
                    if (!t.isNullOrBlank()) {
                        out.add(ImportedTrackSeed(cleanTrackTitle(t), cleanArtist(artist)))
                        return
                    }
                }
                for ((_, value) in obj.entrySet()) {
                    collectAppleTracksFromJson(value, out)
                }
            }
        }
    }

    private fun findHeaderTitleInJson(el: JsonElement): String? {
        when {
            el.isJsonArray -> el.asJsonArray.forEach { child ->
                findHeaderTitleInJson(child)?.let { return it }
            }
            el.isJsonObject -> {
                val obj = el.asJsonObject
                obj.getAsJsonObject("seoData")?.optString("ogTitle")?.let { return it }
                if (obj.optString("itemKind").equals("playlist", ignoreCase = true) ||
                    obj.optString("itemKind").equals("album", ignoreCase = true)
                ) {
                    obj.optString("title")?.let { return it }
                }
                for ((_, value) in obj.entrySet()) {
                    findHeaderTitleInJson(value)?.let { return it }
                }
            }
        }
        return null
    }

    private fun findArtworkUrlInJson(el: JsonElement): String? {
        when {
            el.isJsonArray -> el.asJsonArray.forEach { child ->
                findArtworkUrlInJson(child)?.let { return it }
            }
            el.isJsonObject -> {
                val obj = el.asJsonObject
                val artwork = obj.getAsJsonObject("artwork")?.optString("url")
                if (!artwork.isNullOrBlank()) {
                    return artwork.replace("{w}", "500").replace("{h}", "500").replace("{f}", "jpg")
                }
                for ((_, value) in obj.entrySet()) {
                    findArtworkUrlInJson(value)?.let { return it }
                }
            }
        }
        return null
    }

    private fun collectYouTubeTracksFromJson(el: JsonElement, out: MutableList<ImportedTrackSeed>) {
        when {
            el.isJsonArray -> el.asJsonArray.forEach { collectYouTubeTracksFromJson(it, out) }
            el.isJsonObject -> {
                val obj = el.asJsonObject
                val videoRenderer = obj.getAsJsonObject("playlistVideoRenderer")
                    ?: obj.getAsJsonObject("playlistPanelVideoRenderer")
                if (videoRenderer != null) {
                    val rawTitle = extractYouTubeRunsText(videoRenderer.get("title")).orEmpty()
                    val byline = extractYouTubeRunsText(
                        videoRenderer.get("shortBylineText") ?: videoRenderer.get("longBylineText")
                    ).orEmpty()
                    if (rawTitle.isNotBlank() &&
                        !rawTitle.equals("[Deleted video]", ignoreCase = true) &&
                        !rawTitle.equals("[Private video]", ignoreCase = true)
                    ) {
                        val parsed = parseYouTubeTitleAndArtist(rawTitle, byline)
                        out.add(parsed)
                    }
                    return
                }

                val musicItem = obj.getAsJsonObject("musicResponsiveListItemRenderer")
                if (musicItem != null) {
                    val cols = musicItem.getAsJsonArray("flexColumns")
                    val rawTitle = cols?.getOrNull(0)?.asJsonObjectOrNull()
                        ?.getAsJsonObject("musicResponsiveListItemFlexColumnRenderer")
                        ?.get("text")
                        ?.let { extractYouTubeRunsText(it) }
                        .orEmpty()
                    val rawMeta = cols?.getOrNull(1)?.asJsonObjectOrNull()
                        ?.getAsJsonObject("musicResponsiveListItemFlexColumnRenderer")
                        ?.get("text")
                        ?.let { extractYouTubeRunsText(it) }
                        .orEmpty()
                    val artist = rawMeta.substringBefore(" • ").substringBefore("•").trim()
                    if (rawTitle.isNotBlank()) {
                        out.add(ImportedTrackSeed(cleanTrackTitle(rawTitle), cleanArtist(artist)))
                        return
                    }
                }

                for ((_, value) in obj.entrySet()) {
                    collectYouTubeTracksFromJson(value, out)
                }
            }
        }
    }

    private fun parseYouTubeTitleAndArtist(rawTitle: String, rawChannel: String): ImportedTrackSeed {
        val cleanedChannel = cleanArtist(rawChannel)
        val sepMatch = Regex("""\s+[–—-]\s+""").find(rawTitle)
        if (sepMatch != null) {
            val left = cleanArtist(rawTitle.substring(0, sepMatch.range.first))
            val right = cleanTrackTitle(rawTitle.substring(sepMatch.range.last + 1))
            if (left.isNotBlank() && right.isNotBlank()) {
                return ImportedTrackSeed(right, left)
            }
        }
        return ImportedTrackSeed(cleanTrackTitle(rawTitle), cleanedChannel)
    }

    private fun findYouTubePlaylistTitle(el: JsonElement): String? {
        when {
            el.isJsonArray -> el.asJsonArray.forEach { child ->
                findYouTubePlaylistTitle(child)?.let { return it }
            }
            el.isJsonObject -> {
                val obj = el.asJsonObject
                obj.getAsJsonObject("playlistMetadataRenderer")?.optString("title")?.let { return it }
                obj.getAsJsonObject("playlistHeaderRenderer")?.get("title")
                    ?.let { extractYouTubeRunsText(it) }?.let { return it }
                obj.getAsJsonObject("musicResponsiveHeaderRenderer")?.get("title")
                    ?.let { extractYouTubeRunsText(it) }?.let { return it }
                for ((_, value) in obj.entrySet()) {
                    findYouTubePlaylistTitle(value)?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractYouTubeRunsText(el: JsonElement?): String? {
        val obj = el?.asJsonObjectOrNull() ?: return null
        obj.optString("simpleText")?.let { return it }
        val runs = obj.getAsJsonArray("runs") ?: return null
        return runs.mapNotNull { it.asJsonObjectOrNull()?.optString("text") }
            .joinToString("")
            .takeIf { it.isNotBlank() }
    }

    private fun collectGenericTrackObjectsFromJson(el: JsonElement, out: MutableList<ImportedTrackSeed>) {
        when {
            el.isJsonArray -> el.asJsonArray.forEach { collectGenericTrackObjectsFromJson(it, out) }
            el.isJsonObject -> {
                val obj = el.asJsonObject
                val t = obj.optString("trackName")
                    ?: obj.optString("title")
                    ?: obj.optString("name")
                val a = obj.optString("artistName")
                    ?: obj.optString("artist")
                    ?: obj.optString("artists")
                    ?: obj.optString("secondaryText")
                    ?: obj.getAsJsonObject("artist")?.optString("name")
                if (!t.isNullOrBlank() && !a.isNullOrBlank()) {
                    out.add(ImportedTrackSeed(cleanTrackTitle(t), cleanArtist(a)))
                    return
                }
                for ((_, value) in obj.entrySet()) {
                    collectGenericTrackObjectsFromJson(value, out)
                }
            }
        }
    }

    private fun extractArtistFromJsonLd(obj: JsonObject): String {
        val byArtist = obj.get("byArtist")
        if (byArtist != null) {
            if (byArtist.isJsonObject) {
                return byArtist.asJsonObject.optString("name").orEmpty()
            }
            if (byArtist.isJsonArray) {
                return byArtist.asJsonArray.mapNotNull { it.asJsonObjectOrNull()?.optString("name") }
                    .joinToString(", ")
            }
            if (byArtist.isJsonPrimitive) {
                return byArtist.asString
            }
        }
        val desc = obj.optString("description").orEmpty()
        val match = Regex("""\bby\s+([^·•|]+)""", RegexOption.IGNORE_CASE).find(desc)
        return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun decodeJsString(raw: String): String {
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'x' -> if (i + 3 < raw.length) {
                        raw.substring(i + 2, i + 4).toIntOrNull(16)?.let { out.append(it.toChar()) }
                        i += 4
                        continue
                    }
                    'u' -> if (i + 5 < raw.length) {
                        raw.substring(i + 2, i + 6).toIntOrNull(16)?.let { out.append(it.toChar()) }
                        i += 6
                        continue
                    }
                    '\'' -> { out.append('\''); i += 2; continue }
                    '"' -> { out.append('"'); i += 2; continue }
                    '\\' -> { out.append('\\'); i += 2; continue }
                    'n' -> { out.append('\n'); i += 2; continue }
                    'r' -> { out.append('\r'); i += 2; continue }
                    't' -> { out.append('\t'); i += 2; continue }
                    '/' -> { out.append('/'); i += 2; continue }
                }
            }
            out.append(ch)
            i++
        }
        return out.toString()
    }

    fun unescapeHtml(input: String): String {
        var result = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&#x27;", "'")
            .replace("&nbsp;", " ")
        result = Regex("""&#(\d+);""").replace(result) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }
        result = Regex("""&#x([0-9a-fA-F]+);""").replace(result) { m ->
            m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
        }
        return result
    }

    private fun JsonElement.asJsonObjectOrNull(): JsonObject? =
        if (isJsonObject) asJsonObject else null

    private fun JsonObject.optString(key: String): String? {
        val el = get(key) ?: return null
        return if (el.isJsonPrimitive) el.asString else null
    }

    private fun JsonArray.getOrNull(index: Int): JsonElement? =
        if (index in 0 until size()) get(index) else null
}
