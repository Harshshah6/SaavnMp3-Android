package com.harsh.shah.saavnmp3.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room.databaseBuilder
import androidx.room.RoomDatabase
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.records.AlbumSearch
import com.harsh.shah.saavnmp3.records.AlbumsSearch
import com.harsh.shah.saavnmp3.records.ArtistSearch
import com.harsh.shah.saavnmp3.records.ArtistsSearch
import com.harsh.shah.saavnmp3.records.ChartsResponse
import com.harsh.shah.saavnmp3.records.GlobalSearch
import com.harsh.shah.saavnmp3.records.PlaylistSearch
import com.harsh.shah.saavnmp3.records.PlaylistsSearch
import com.harsh.shah.saavnmp3.records.SongResponse
import com.harsh.shah.saavnmp3.records.SongSearch
import com.harsh.shah.saavnmp3.records.TrendingSongsResponse
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries.Library
import androidx.core.content.edit

/**
 * Drop-in replacement for your old SharedPreferenceManager that uses Room.
 * 
 * Notes:
 * - This keeps the same public API-method names so you can replace the file with minimal changes.
 * - For compatibility this version allows main-thread DB queries (allowMainThreadQueries).
 * This is convenient for drop-in replacement but not recommended for long-term (remove it later
 * and call write/read methods on background threads).
 * - Run migrateFromOldPrefs(context, onComplete) once (e.g. in Application.onCreate) to move
 * existing entries from SharedPreferences named "cache" into Room. After verifying, call
 * clearOldPrefsAsync(context, onComplete) to free space.
 */

// ---------- Room single-table key/value entity & DAO & DB ----------
@Entity(tableName = "key_value")
internal class KeyValue(
    @PrimaryKey var key: String,
    @ColumnInfo(name = "json") var json: String?,
    @ColumnInfo(name = "last_updated") var lastUpdated: Long
)

@Dao
internal interface KeyValueDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(kv: KeyValue)

    @Query("SELECT json FROM key_value WHERE key = :key LIMIT 1")
    fun getJson(key: String?): String?

    @Query("SELECT COUNT(*) > 0 FROM key_value WHERE key = :key")
    fun exists(key: String?): Boolean

    @Query("DELETE FROM key_value WHERE key = :key")
    fun deleteByKey(key: String?)

    @Query("DELETE FROM key_value WHERE key LIKE 'search://%' OR key LIKE 'artistData://%' OR (key NOT IN ('saved_libraries', 'user_liked_songs', 'user_recently_played_songs', 'track_quality', 'autoplay_recommendations', 'home_language_filter', 'last_played_artist_id', 'last_played_artist_name') AND key NOT LIKE 'user_%' AND key NOT LIKE '#%')")
    fun clearCacheData(): Int

    @Query("SELECT * FROM key_value")
    fun getAll(): List<KeyValue>
}

@Database(entities = [KeyValue::class], version = 1, exportSchema = false)
internal abstract class AppDatabase : RoomDatabase() {
    abstract fun keyValueDao(): KeyValueDao
}

class SharedPreferenceManager private constructor(context: Context) {
    // IMPORTANT: allowMainThreadQueries is enabled here for drop-in sync compatibility.
    // Recommended: remove allowMainThreadQueries() and perform DB operations off the UI thread.
    private val db: AppDatabase = databaseBuilder<AppDatabase>(
        context.applicationContext,
        AppDatabase::class.java,
        "saavn_cache.db"
    )
        .allowMainThreadQueries()
        .build()
    private val dao: KeyValueDao = db.keyValueDao()
    private val gson: Gson = Gson()

    val sharedPreferences: SharedPreferences?
        // keep a small in-memory SharedPreferences reference only used during migration/clear
        get() =// we keep this method to preserve your API; it's no longer the primary store
            null

    // ---------- Internal helpers to map keys ----------
    private fun keyForSearch(query: String): String {
        return "search://$query"
    }

    private fun keyForArtistData(artistId: String): String {
        return "artistData://$artistId"
    }

    private fun now(): Long {
        return System.currentTimeMillis()
    }

    // ---------- Generic put/get/remove helpers (synchronous) ----------
    internal fun putJson(key: String, json: String?) {
        dao.upsert(KeyValue(key, json, now()))
    }

    internal fun getJson(key: String?): String? {
        return dao.getJson(key)
    }

    private fun containsKey(key: String?): Boolean {
        return dao.exists(key)
    }

    private fun removeKey(key: String?) {
        dao.deleteByKey(key)
    }

    var homeSongsRecommended: SongSearch?
        get() {
            val json = getJson("home_songs_recommended")
            return if (json.isNullOrEmpty()) null else gson.fromJson(
                json,
                SongSearch::class.java
            )
        }
        // ---------- Methods mapped from your old SharedPreferenceManager ----------
        set(songSearch) {
            putJson("home_songs_recommended", gson.toJson(songSearch))
        }

    var homeArtistsRecommended: ArtistsSearch?
        get() {
            val json = getJson("home_artists_recommended")
            return if (json.isNullOrEmpty()) null else gson.fromJson(
                json,
                ArtistsSearch::class.java
            )
        }
        // home artists recommended
        set(artistsRecommended) {
            putJson("home_artists_recommended", gson.toJson(artistsRecommended))
        }

    var homeAlbumsRecommended: AlbumsSearch?
        get() {
            val json = getJson("home_albums_recommended")
            return if (json.isNullOrEmpty()) null else gson.fromJson(
                json,
                AlbumsSearch::class.java
            )
        }
        // home albums recommended
        set(albumsSearch) {
            putJson("home_albums_recommended", gson.toJson(albumsSearch))
        }

    var homePlaylistRecommended: PlaylistsSearch?
        get() {
            val json = getJson("home_playlists_recommended")
            return if (json.isNullOrEmpty()) null else gson.fromJson(
                json,
                PlaylistsSearch::class.java
            )
        }
        // home playlists recommended
        set(playlistsSearch) {
            putJson("home_playlists_recommended", gson.toJson(playlistsSearch))
        }

    var homeTrendingSongs: TrendingSongsResponse?
        get() {
            val json = getJson("home_trending_songs")
            return if (json.isNullOrEmpty()) null else gson.fromJson(
                json,
                TrendingSongsResponse::class.java
            )
        }
        set(trendingSongs) {
            putJson("home_trending_songs", gson.toJson(trendingSongs))
        }

    var homeCharts: ChartsResponse?
        get() {
            val json = getJson("home_charts")
            return if (json.isNullOrEmpty()) null else gson.fromJson(
                json,
                ChartsResponse::class.java
            )
        }
        set(charts) {
            putJson("home_charts", gson.toJson(charts))
        }

    // song response by id
    fun setSongResponseById(id: String?, songSearch: SongResponse?) {
        if (id == null) return
        putJson(id, gson.toJson(songSearch))
    }

    fun getSongResponseById(id: String?): SongResponse? {
        if (id == null) return null
        val json = getJson(id)
        if (json.isNullOrEmpty()) return null
        return try {
            gson.fromJson(json, SongResponse::class.java)
        } catch (_: Exception) {
            null
        }
    }

    fun isSongResponseById(id: String?): Boolean {
        if (id == null) return false
        return containsKey(id)
    }

    // album response by id
    fun setAlbumResponseById(id: String?, albumSearch: AlbumSearch?) {
        if (id == null) return
        putJson(id, gson.toJson(albumSearch))
    }

    fun getAlbumResponseById(id: String?): AlbumSearch? {
        if (id == null) return null
        val json = getJson(id)
        if (json.isNullOrEmpty()) return null
        return try {
            gson.fromJson(json, AlbumSearch::class.java)
        } catch (_: Exception) {
            null
        }
    }

    // playlist response by id
    fun setPlaylistResponseById(id: String?, playlistSearch: PlaylistSearch?) {
        if (id == null) return
        putJson(id, gson.toJson(playlistSearch))
    }

    fun getPlaylistResponseById(id: String?): PlaylistSearch? {
        if (id == null) return null
        val json = getJson(id)
        if (json.isNullOrEmpty()) return null
        return try {
            gson.fromJson(json, PlaylistSearch::class.java)
        } catch (_: Exception) {
            null
        }
    }

    var trackQuality: String?
        get() = "320kbps"
        set(_) {}

    var savedLibrariesData: SavedLibraries?
        get() {
            val json = getJson("saved_libraries")
            return if (json.isNullOrEmpty()) null else gson.fromJson(
                json,
                SavedLibraries::class.java
            )
        }
        // saved libraries (full object)
        set(savedLibraries) {
            putJson("saved_libraries", gson.toJson(savedLibraries))
        }

    // add library to saved libraries (keeps same semantics as original)
    fun addLibraryToSavedLibraries(library: Library?) {
        if (library == null) return
        var savedLibraries = this.savedLibrariesData
        if (savedLibraries == null) savedLibraries = SavedLibraries(ArrayList())
        // make defensive copy of list if needed; assuming lists() returns modifiable list
        var list = savedLibraries.lists
        if (list == null) {
            list = ArrayList()
            // if SavedLibraries has a setter, ideally set here; we assume lists() returns modifiable list
        }
        list.add(library)
        val sorted = sortLibrariesLikedLast(list)
        list.clear()
        list.addAll(sorted)
        // reserialize full object
        this.savedLibrariesData = savedLibraries
    }

    fun removeLibraryFromSavedLibraries(index: Int) {
        val savedLibraries = this.savedLibrariesData ?: return
        val list = savedLibraries.lists ?: return
        if (index < 0 || index >= list.size) return
        list.removeAt(index)
        this.savedLibrariesData = savedLibraries
    }

    // saved library by id (stored under the id key)
    fun setSavedLibraryDataById(id: String?, library: Library?) {
        if (id == null || library == null) return
        putJson(id, gson.toJson(library))
    }

    fun getSavedLibraryDataById(id: String?): Library? {
        if (id == null) return null
        val json = getJson(id)
        if (json.isNullOrEmpty()) return null
        return try {
            gson.fromJson(json, Library::class.java)
        } catch (e: Exception) {
            null
        }
    }

    fun renameLibrary(libraryId: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (libraryId.isBlank() || trimmed.isEmpty()) return false
        val saved = this.savedLibrariesData ?: return false
        val lists = saved.lists ?: return false
        val index = lists.indexOfFirst { it?.id == libraryId }
        if (index < 0) return false
        val existing = lists[index] ?: return false
        val updated = existing.copy(name = trimmed)
        lists[index] = updated
        this.savedLibrariesData = saved
        setSavedLibraryDataById(libraryId, updated)
        return true
    }

    fun updateLibrary(updated: Library) {
        val id = updated.id ?: return
        val saved = this.savedLibrariesData ?: return
        val lists = saved.lists ?: return
        val index = lists.indexOfFirst { it?.id == id }
        if (index >= 0) {
            lists[index] = updated
            this.savedLibrariesData = saved
        }
        setSavedLibraryDataById(id, updated)
    }

    fun reorderNonLikedLibraries(reorderedNonLiked: List<Library>) {
        val saved = this.savedLibrariesData ?: return
        val liked = saved.lists?.filterNotNull()?.filter { isLikedSongsLibrary(it) }.orEmpty()
        val combined = ArrayList<Library?>(reorderedNonLiked.size + liked.size)
        combined.addAll(reorderedNonLiked)
        combined.addAll(liked)
        this.savedLibrariesData = SavedLibraries(combined)
    }

    fun duplicateLibrary(source: Library): Library {
        val newId = "#${System.currentTimeMillis()}"
        val copy = source.copy(
            id = newId,
            isCreatedByUser = true,
            isAlbum = false,
            name = "${source.name.orEmpty().ifBlank { "Playlist" }} (Copy)",
            songs = source.songs?.mapTo(ArrayList()) { it } ?: ArrayList(),
            sourceUrl = null,
            sourcePlatform = null,
            autoSync = false
        )
        addLibraryToSavedLibraries(copy)
        setSavedLibraryDataById(newId, copy)
        return copy
    }

    // search cache
    fun setSearchResultCache(query: String?, searchResult: GlobalSearch?) {
        if (query == null) return
        putJson(keyForSearch(query), gson.toJson(searchResult))
    }

    fun getSearchResult(query: String?): GlobalSearch? {
        if (query == null) return null
        val json = getJson(keyForSearch(query))
        return if (json.isNullOrEmpty()) null else gson.fromJson(
            json,
            GlobalSearch::class.java
        )
    }

    // artist data
    fun setArtistData(artistID: String?, artistSearch: ArtistSearch?) {
        if (artistID == null) return
        putJson(keyForArtistData(artistID), gson.toJson(artistSearch))
    }

    fun getArtistData(artistId: String?): ArtistSearch? {
        if (artistId == null) return null
        val json = getJson(keyForArtistData(artistId))
        return if (json.isNullOrEmpty()) null else gson.fromJson(
            json,
            ArtistSearch::class.java
        )
    }

    // ---------- Liked Songs ----------
    fun getLikedSongs(): MutableList<SavedLibraries.Library.Songs> {
        val json = getJson(KEY_LIKED_SONGS)
        if (json.isNullOrEmpty()) return ArrayList()
        return try {
            val type = object : com.google.gson.reflect.TypeToken<MutableList<SavedLibraries.Library.Songs>>() {}.type
            gson.fromJson(json, type) ?: ArrayList()
        } catch (e: Exception) {
            ArrayList()
        }
    }

    fun isSongLiked(id: String?): Boolean {
        if (id.isNullOrEmpty()) return false
        val list = getLikedSongs()
        return list.any { it.id == id }
    }

    fun toggleLikedSong(song: SavedLibraries.Library.Songs): Boolean {
        if (song.id.isNullOrEmpty()) return false
        val list = getLikedSongs()
        val index = list.indexOfFirst { it.id == song.id }
        val nowLiked: Boolean
        if (index >= 0) {
            list.removeAt(index)
            nowLiked = false
        } else {
            list.add(0, song)
            nowLiked = true
        }
        putJson(KEY_LIKED_SONGS, gson.toJson(list))
        syncLikedSongsToLibrary(list)
        return nowLiked
    }

    private fun syncLikedSongsToLibrary(likedSongs: List<SavedLibraries.Library.Songs>) {
        val savedLibraries = this.savedLibrariesData ?: SavedLibraries(ArrayList())
        val lists = savedLibraries.lists ?: ArrayList()
        val likedLibId = LIKED_SONGS_LIBRARY_ID
        val existingIndex = lists.indexOfFirst { it?.id == likedLibId }

        val coverImage = likedSongs.firstOrNull()?.image ?: ""
        val likedLibrary = SavedLibraries.Library(
            id = likedLibId,
            isCreatedByUser = true,
            isAlbum = false,
            name = "Liked Songs",
            image = coverImage,
            description = "${likedSongs.size} songs",
            songs = likedSongs.toMutableList()
        )

        if (existingIndex >= 0) {
            lists.removeAt(existingIndex)
            lists.add(likedLibrary)
        } else if (likedSongs.isNotEmpty()) {
            lists.add(likedLibrary)
        }
        this.savedLibrariesData = savedLibraries
        setSavedLibraryDataById(likedLibId, likedLibrary)
    }

    /** Removes a song from any user-created, imported, or Liked Songs playlist and persists it. */
    fun removeSongFromLibrary(
        libraryId: String,
        songId: String,
        indexHint: Int = -1
    ): Library? {
        if (libraryId.isBlank() || songId.isBlank()) return null

        if (libraryId == LIKED_SONGS_LIBRARY_ID) {
            val liked = getLikedSongs()
            val idx = if (indexHint in liked.indices && liked[indexHint].id == songId) {
                indexHint
            } else {
                liked.indexOfFirst { it.id == songId }
            }
            if (idx >= 0) {
                liked.removeAt(idx)
                putJson(KEY_LIKED_SONGS, gson.toJson(liked))
                syncLikedSongsToLibrary(liked)
            }
            return getSavedLibraryDataById(LIKED_SONGS_LIBRARY_ID)
        }

        val savedLibraries = this.savedLibrariesData ?: return null
        val lists = savedLibraries.lists ?: return null
        val target = lists.firstOrNull { it?.id == libraryId } ?: return null
        val songs = target.songs ?: return target

        val removeIdx = if (indexHint in songs.indices && songs[indexHint]?.id == songId) {
            indexHint
        } else {
            songs.indexOfFirst { it?.id == songId }
        }
        if (removeIdx >= 0) {
            songs.removeAt(removeIdx)
            this.savedLibrariesData = savedLibraries
            if (getSavedLibraryDataById(libraryId) != null) {
                setSavedLibraryDataById(libraryId, target)
            }
        }
        return target
    }

    // ---------- Recently Played ----------
    fun getRecentlyPlayed(): MutableList<SavedLibraries.Library.Songs> {
        val json = getJson(KEY_RECENTLY_PLAYED)
        if (json.isNullOrEmpty()) return ArrayList()
        return try {
            val type = object : com.google.gson.reflect.TypeToken<MutableList<SavedLibraries.Library.Songs>>() {}.type
            gson.fromJson(json, type) ?: ArrayList()
        } catch (e: Exception) {
            ArrayList()
        }
    }

    fun addRecentlyPlayed(
        song: SavedLibraries.Library.Songs,
        artistId: String? = null,
        artistName: String? = null
    ) {
        if (song.id.isNullOrEmpty()) return
        val list = getRecentlyPlayed()
        list.removeAll { it.id == song.id }
        list.add(0, song)
        val cappedList = if (list.size > 30) list.take(30).toMutableList() else list
        putJson(KEY_RECENTLY_PLAYED, gson.toJson(cappedList))

        if (!artistId.isNullOrEmpty()) lastPlayedArtistId = artistId
        if (!artistName.isNullOrEmpty()) lastPlayedArtistName = artistName
    }

    // ---------- Autoplay & Recommendations Preferences ----------
    var isAutoplayEnabled: Boolean
        get() {
            val json = getJson(KEY_AUTOPLAY)
            if (json.isNullOrEmpty()) return true
            return try {
                gson.fromJson(json, Boolean::class.java)
            } catch (e: Exception) {
                true
            }
        }
        set(value) {
            putJson(KEY_AUTOPLAY, gson.toJson(value))
        }

    var homeLanguageFilter: String
        get() {
            val json = getJson("home_language_filter")
            if (json.isNullOrEmpty()) return "All"
            return try {
                gson.fromJson(json, String::class.java) ?: "All"
            } catch (e: Exception) {
                "All"
            }
        }
        set(value) {
            putJson("home_language_filter", gson.toJson(value))
        }

    var lastPlayedArtistId: String?
        get() {
            val json = getJson(KEY_LAST_ARTIST_ID)
            return if (json.isNullOrEmpty()) null else try {
                gson.fromJson(json, String::class.java)
            } catch (e: Exception) { null }
        }
        set(value) {
            putJson(KEY_LAST_ARTIST_ID, gson.toJson(value))
        }

    var lastPlayedArtistName: String?
        get() {
            val json = getJson(KEY_LAST_ARTIST_NAME)
            return if (json.isNullOrEmpty()) null else try {
                gson.fromJson(json, String::class.java)
            } catch (e: Exception) { null }
        }
        set(value) {
            putJson(KEY_LAST_ARTIST_NAME, gson.toJson(value))
        }

    // ---------- Migration helpers for one-time migration ----------
    /**
     * Migrate all entries from the old SharedPreferences named "cache" into Room.
     * This runs synchronously (it can be called from Application.onCreate). It iterates all keys
     * in the old prefs and upserts their value (strings/primitives) into Room under the same key.
     * 
     * You can pass a Runnable for onComplete which will run after migration (on the caller thread).
     * Recommended: call this once in Application.onCreate and then verify data in Room.
     */
    fun migrateFromOldPrefs(context: Context, onComplete: Runnable?) {
        val prefs = context.applicationContext
            .getSharedPreferences(OLD_PREFS_NAME, Context.MODE_PRIVATE)
        val all = prefs.all
        now()
        if (all == null) {
            onComplete?.run()
            return
        }
        for (entry in all.entries) {
            val key: String = entry.key!!
            val value: Any = entry.value ?: continue
            // In your previous manager, values were JSON strings for complex objects.
            // But there may be primitives (boolean, int, etc.). Serialize everything with Gson for consistency.
            val json: String? = value as? String ?: gson.toJson(value)
            putJson(key, json)
        }
        onComplete?.run()
    }

    /**
     * Clear the old SharedPreferences (async-friendly, but uses allowMainThreadQueries for this file).
     * Call this only after you verified migration succeeded and Room contains your data.
     */
    fun clearOldPrefsAsync(context: Context, onComplete: Runnable?) {
        val prefs = context.applicationContext
            .getSharedPreferences(OLD_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { clear() }
        onComplete?.run()
    }

    fun clearCacheAsync(context: Context, onComplete: Runnable? = null) {
        Thread {
            try {
                dao.clearCacheData()
                clearOldPrefsAsync(context, null)
                // Clear Glide disk cache
                runCatching {
                    com.bumptech.glide.Glide.get(context.applicationContext).clearDiskCache()
                }
            } catch (e: Exception) {
                android.util.Log.e("SharedPreferenceManager", "Error clearing cache", e)
            } finally {
                onComplete?.let {
                    android.os.Handler(android.os.Looper.getMainLooper()).post(it)
                }
            }
        }.start()
    }

    companion object {
        // ---------- Singleton and helpers ----------
        private var instance: SharedPreferenceManager? = null

        // old SharedPreferences name used by your previous manager
        private const val OLD_PREFS_NAME = "cache"

        private const val KEY_LIKED_SONGS = "user_liked_songs"
        const val LIKED_SONGS_LIBRARY_ID = "user_liked_songs_library"
        private const val KEY_RECENTLY_PLAYED = "user_recently_played_songs"
        private const val KEY_AUTOPLAY = "autoplay_recommendations"
        private const val KEY_LAST_ARTIST_ID = "last_played_artist_id"
        private const val KEY_LAST_ARTIST_NAME = "last_played_artist_name"

        fun isLikedSongsLibrary(library: Library?): Boolean =
            library?.id == LIKED_SONGS_LIBRARY_ID

        /** Orders playlists so Liked Songs always appears at the end. */
        fun sortLibrariesLikedLast(lists: List<Library?>?): MutableList<Library?> {
            val nonNull = lists?.filterNotNull().orEmpty()
            val (liked, others) = nonNull.partition { isLikedSongsLibrary(it) }
            return (others + liked).toMutableList()
        }

        fun getInstance(context: Context): SharedPreferenceManager {
            if (instance == null) instance = SharedPreferenceManager(context)
            return instance!!
        }
    }
}
