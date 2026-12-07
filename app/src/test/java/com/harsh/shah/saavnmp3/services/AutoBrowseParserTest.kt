package com.harsh.shah.saavnmp3.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [AutoBrowseParser]. Each test pins one backend response
 * shape the car browse tree depends on. The playlist-detail case is a
 * regression test: `data.songs` arrives as a direct array (not an object
 * with `results`), which used to throw during parsing and blank the tab.
 *
 * NB: assertions use raw DTO fields only (`song.id`, `song.name`). The
 * `name()` helpers need Android's Html parser and cannot run on the JVM.
 */
class AutoBrowseParserTest {

    private fun songJson(id: String, name: String) = """
        {"id":"$id","name":"$name","type":"song","year":"2024"}
    """.trimIndent()

    @Test
    fun parsesSearchResultsShape() {
        val response = """
            {"success":true,"data":{"total":2,"start":0,"results":[
              ${songJson("s1", "First Song")},
              ${songJson("s2", "Second Song")}
            ]}}
        """.trimIndent()

        val songs = AutoBrowseParser.parseSongs(response)

        assertEquals(listOf("s1", "s2"), songs.map { it?.id })
        assertEquals("First Song", songs[0]?.name)
    }

    @Test
    fun parsesPlaylistDetailSongsArray() {
        val response = """
            {"success":true,"data":{"id":"pl1","name":"Hits",
              "songs":[${songJson("s3", "Playlist Song")}]}}
        """.trimIndent()

        val songs = AutoBrowseParser.parseSongs(response)

        assertEquals(1, songs.size)
        assertEquals("s3", songs[0]?.id)
    }

    @Test
    fun parsesNestedSongsResultsShape() {
        val response = """
            {"success":true,"data":{"songs":{"results":[${songJson("s4", "Nested")} ]}}}
        """.trimIndent()

        val songs = AutoBrowseParser.parseSongs(response)

        assertEquals(listOf("s4"), songs.map { it?.id })
    }

    @Test
    fun parsesBareDataArrayShape() {
        val response = """
            {"success":true,"data":[
              ${songJson("s6", "Trending One")},
              ${songJson("s7", "Trending Two")}
            ]}
        """.trimIndent()

        val songs = AutoBrowseParser.parseSongs(response)

        assertEquals(listOf("s6", "s7"), songs.map { it?.id })
    }

    @Test
    fun emptyResultsYieldEmptyList() {
        assertTrue(
            AutoBrowseParser.parseSongs(
                """{"success":true,"data":{"total":0,"results":[]}}"""
            ).isEmpty()
        )
    }

    @Test
    fun missingDataYieldsEmptyList() {
        assertTrue(AutoBrowseParser.parseSongs("""{"success":false}""").isEmpty())
    }

    @Test
    fun garbageInputYieldsEmptyList() {
        assertTrue(AutoBrowseParser.parseSongs("not json at all").isEmpty())
        assertTrue(AutoBrowseParser.parseSongs("").isEmpty())
        assertTrue(AutoBrowseParser.parseSongs(null).isEmpty())
    }

    @Test
    fun unparseableEntriesAreSkipped() {
        val response = """
            {"success":true,"data":{"results":[
              ${songJson("s5", "Good")},
              "just a string"
            ]}}
        """.trimIndent()

        val songs = AutoBrowseParser.parseSongs(response)

        assertEquals(listOf("s5"), songs.map { it?.id })
    }
}
