package com.harsh.shah.saavnmp3

import com.harsh.shah.saavnmp3.utils.ExternalPlaylistParser
import com.harsh.shah.saavnmp3.utils.ExternalPlaylistParser.PlaylistImportBlockedException
import com.harsh.shah.saavnmp3.utils.ExternalPlaylistParser.PlaylistSource
import com.harsh.shah.saavnmp3.utils.PlaylistTrackMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalPlaylistParserTest {

    @Test
    fun detectSource_identifiesAllSupportedPlatforms() {
        assertEquals(PlaylistSource.SPOTIFY, ExternalPlaylistParser.detectSource("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals(PlaylistSource.SPOTIFY, ExternalPlaylistParser.detectSource("https://spotify.link/abc123"))
        assertEquals(PlaylistSource.APPLE_MUSIC, ExternalPlaylistParser.detectSource("https://music.apple.com/in/playlist/top-hits/pl.123"))
        assertEquals(PlaylistSource.YOUTUBE_MUSIC, ExternalPlaylistParser.detectSource("https://music.youtube.com/playlist?list=PLxyz123"))
        assertEquals(PlaylistSource.YOUTUBE_MUSIC, ExternalPlaylistParser.detectSource("https://www.youtube.com/playlist?list=PLxyz123"))
        assertEquals(PlaylistSource.AMAZON_MUSIC, ExternalPlaylistParser.detectSource("https://music.amazon.in/playlists/B08XYZ"))
        assertEquals(PlaylistSource.CSV_OR_TEXT, ExternalPlaylistParser.detectSource("Kesariya - Arijit Singh\nApna Bana Le - Arijit Singh"))
    }

    @Test
    fun parseSpotifyHtml_parsesEmbedNextData() {
        val html = """
            <html><head><title>Chill Mix</title></head><body>
            <script id="__NEXT_DATA__" type="application/json">
            {
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "name": "Bollywood Romance",
                        "coverArt": { "sources": [{ "url": "https://i.scdn.co/image/cover.jpg" }] },
                        "trackList": [
                          { "title": "Kesariya (From \"Brahmastra\")", "subtitle": "Pritam, Arijit Singh" },
                          { "title": "Apna Bana Le", "subtitle": "Sachin-Jigar, Arijit Singh" }
                        ]
                      }
                    }
                  }
                }
              }
            }
            </script></body></html>
        """.trimIndent()

        val parsed = ExternalPlaylistParser.parseSpotifyHtml(html)
        assertNotNull(parsed)
        assertEquals("Bollywood Romance", parsed!!.title)
        assertEquals(PlaylistSource.SPOTIFY, parsed.source)
        assertEquals("https://i.scdn.co/image/cover.jpg", parsed.coverUrl)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Kesariya (From \"Brahmastra\")", parsed.tracks[0].title)
        assertEquals("Pritam, Arijit Singh", parsed.tracks[0].artist)
        assertEquals("Apna Bana Le", parsed.tracks[1].title)
    }

    @Test
    fun parseAppleMusicHtml_parsesSerializedServerDataAndJsonLd() {
        val appleHtml = """
            <html>
            <head>
              <script type="application/ld+json">
              {
                "@type": "MusicPlaylist",
                "name": "Apple Late Night Vibes",
                "track": [
                  { "name": "Blinding Lights", "byArtist": { "name": "The Weeknd" } },
                  { "name": "Starboy", "byArtist": [{ "name": "The Weeknd" }, { "name": "Daft Punk" }] }
                ]
              }
              </script>
            </head>
            <body></body>
            </html>
        """.trimIndent()

        val parsed = ExternalPlaylistParser.parseAppleMusicHtml(appleHtml)
        assertNotNull(parsed)
        assertEquals("Apple Late Night Vibes", parsed!!.title)
        assertEquals(PlaylistSource.APPLE_MUSIC, parsed.source)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Blinding Lights", parsed.tracks[0].title)
        assertEquals("The Weeknd", parsed.tracks[0].artist)
        assertEquals("The Weeknd, Daft Punk", parsed.tracks[1].artist)
    }

    @Test
    fun parseYouTubeHtml_parsesYtInitialDataAndCleansTitles() {
        val ytHtml = """
            <html><head><meta property="og:title" content="Road Trip Mix - YouTube"></head>
            <body><script>
            var ytInitialData = {
              "metadata": { "playlistMetadataRenderer": { "title": "Road Trip Mix" } },
              "contents": {
                "items": [
                  {
                    "playlistVideoRenderer": {
                      "title": { "runs": [{ "text": "Arijit Singh - Tum Hi Ho (Official Video)" }] },
                      "shortBylineText": { "runs": [{ "text": "T-Series" }] }
                    }
                  },
                  {
                    "playlistVideoRenderer": {
                      "title": { "runs": [{ "text": "Raataan Lambiyan (Official Audio)" }] },
                      "shortBylineText": { "runs": [{ "text": "Jubin Nautiyal - Topic" }] }
                    }
                  }
                ]
              }
            };
            </script></body></html>
        """.trimIndent()

        val parsed = ExternalPlaylistParser.parseYouTubeHtml(ytHtml)
        assertNotNull(parsed)
        assertEquals("Road Trip Mix", parsed!!.title)
        assertEquals(PlaylistSource.YOUTUBE_MUSIC, parsed.source)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Tum Hi Ho", parsed.tracks[0].title)
        assertEquals("Arijit Singh", parsed.tracks[0].artist)
        assertEquals("Raataan Lambiyan", parsed.tracks[1].title)
        assertEquals("Jubin Nautiyal", parsed.tracks[1].artist)
    }

    @Test(expected = PlaylistImportBlockedException::class)
    fun parseAmazonMusicHtml_throwsHonestErrorOnCaptchaChallenge() {
        val captchaHtml = """
            <html><body>
            <form action="/errors/validateCaptcha">
              <p>Type the characters you see in this image</p>
            </form>
            </body></html>
        """.trimIndent()

        ExternalPlaylistParser.parseHtmlBySource(
            captchaHtml,
            "https://music.amazon.com/playlists/B08TEST",
            PlaylistSource.AMAZON_MUSIC
        )
    }

    @Test
    fun parseAmazonMusicHtml_parsesJsonLdPlaylist() {
        val amazonHtml = """
            <html><head>
              <script type="application/ld+json">
              {
                "@type": "MusicPlaylist",
                "name": "Amazon Pop Hits",
                "track": [
                  { "name": "Levitating", "byArtist": { "name": "Dua Lipa" } }
                ]
              }
              </script>
            </head></html>
        """.trimIndent()

        val parsed = ExternalPlaylistParser.parseAmazonMusicHtml(amazonHtml)
        assertNotNull(parsed)
        assertEquals("Amazon Pop Hits", parsed!!.title)
        assertEquals(1, parsed.tracks.size)
        assertEquals("Levitating", parsed.tracks[0].title)
        assertEquals("Dua Lipa", parsed.tracks[0].artist)
    }

    @Test
    fun parseStructuredTextOrCsv_supportsCsvM3uAndPlainText() {
        val csv = """
            Track URI,Track Name,Artist Name(s),Album Name
            spotify:track:1,"Hello, World","Pritam; Arijit Singh",Brahmastra
            spotify:track:2,Kesariya,Arijit Singh,Brahmastra
        """.trimIndent()
        val parsedCsv = ExternalPlaylistParser.parseStructuredTextOrCsv(csv, "Spotify Export")
        assertNotNull(parsedCsv)
        assertEquals("Spotify Export", parsedCsv!!.title)
        assertEquals(2, parsedCsv.tracks.size)
        assertEquals("Hello, World", parsedCsv.tracks[0].title)
        assertEquals("Pritam, Arijit Singh", parsedCsv.tracks[0].artist)

        val m3u = """
            #EXTM3U
            #PLAYLIST:Workout Beats
            #EXTINF:210,Imagine Dragons - Believer
            #EXTINF:195,The Weeknd - Blinding Lights
        """.trimIndent()
        val parsedM3u = ExternalPlaylistParser.parseStructuredTextOrCsv(m3u)
        assertNotNull(parsedM3u)
        assertEquals("Workout Beats", parsedM3u!!.title)
        assertEquals(2, parsedM3u.tracks.size)
        assertEquals("Believer", parsedM3u.tracks[0].title)
        assertEquals("Imagine Dragons", parsedM3u.tracks[0].artist)

        val plain = """
            1. Apna Bana Le - Arijit Singh
            2. Shayad by Arijit Singh
        """.trimIndent()
        val parsedPlain = ExternalPlaylistParser.parseStructuredTextOrCsv(plain, "My List")
        assertNotNull(parsedPlain)
        assertEquals(2, parsedPlain!!.tracks.size)
        assertEquals("Apna Bana Le", parsedPlain.tracks[0].title)
        assertEquals("Arijit Singh", parsedPlain.tracks[0].artist)
        assertEquals("Shayad", parsedPlain.tracks[1].title)
        assertEquals("Arijit Singh", parsedPlain.tracks[1].artist)
    }

    @Test
    fun trackMatcher_prefersExactOriginalOverRemix() {
        val exactScore = PlaylistTrackMatcher.scoreMatch(
            seedTitle = "Kesariya",
            seedArtist = "Arijit Singh",
            candidateTitle = "Kesariya",
            candidateArtist = "Pritam, Arijit Singh"
        )
        val remixScore = PlaylistTrackMatcher.scoreMatch(
            seedTitle = "Kesariya",
            seedArtist = "Arijit Singh",
            candidateTitle = "Kesariya (Slowed & Lofi Remix)",
            candidateArtist = "DJ Test"
        )
        assertTrue("Exact original ($exactScore) must beat remix ($remixScore)", exactScore > remixScore)
    }
}
