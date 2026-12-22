package com.harsh.shah.saavnmp3.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.PrimaryKey
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale

@Entity(tableName = "play_events")
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "song_id") val songId: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "artist_name") val artistName: String,
    @ColumnInfo(name = "album_name") val albumName: String,
    @ColumnInfo(name = "image_url") val imageUrl: String,
    @ColumnInfo(name = "duration_played_ms") val durationPlayedMs: Long,
    @ColumnInfo(name = "played_at_ms") val playedAtMs: Long
)

@Dao
internal interface PlayEventsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(event: PlayEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(events: List<PlayEventEntity>)

    @Query("SELECT * FROM play_events ORDER BY played_at_ms DESC")
    fun getAll(): List<PlayEventEntity>

    @Query("DELETE FROM play_events")
    fun clearAll()
}

@Database(entities = [PlayEventEntity::class], version = 1, exportSchema = false)
internal abstract class StatsDatabase : RoomDatabase() {
    abstract fun playEventsDao(): PlayEventsDao
}

/**
 * Local listening telemetry and Wrapped statistics engine stored strictly on-device in Room.
 */
object ListeningStatsManager {

    private const val DB_NAME = "melotune_stats.db"
    const val MIN_VALID_PLAY_MS = 5000L

    enum class Period(val label: String, val windowMs: Long?) {
        WEEK("7 Days", 7L * 24 * 60 * 60 * 1000L),
        MONTH("30 Days", 30L * 24 * 60 * 60 * 1000L),
        ALL_TIME("All Time", null)
    }

    data class RankedSong(
        val songId: String,
        val title: String,
        val artistName: String,
        val imageUrl: String,
        val playCount: Int,
        val totalMs: Long
    )

    data class RankedGroup(
        val name: String,
        val imageUrl: String,
        val playCount: Int,
        val totalMs: Long
    )

    data class StatsSummary(
        val period: Period,
        val totalPlayCount: Int,
        val totalListeningMs: Long,
        val uniqueSongs: Int,
        val uniqueArtists: Int,
        val peakTimeOfDay: String,
        val topSongs: List<RankedSong>,
        val topArtists: List<RankedGroup>,
        val topAlbums: List<RankedGroup>
    )

    @Volatile
    private var dbInstance: StatsDatabase? = null

    private fun getDb(context: Context): StatsDatabase {
        return dbInstance ?: synchronized(this) {
            dbInstance ?: Room.databaseBuilder(
                context.applicationContext,
                StatsDatabase::class.java,
                DB_NAME
            )
                .allowMainThreadQueries()
                .build()
                .also { dbInstance = it }
        }
    }

    fun recordPlaySession(
        context: Context,
        songId: String?,
        title: String?,
        artistName: String?,
        albumName: String?,
        imageUrl: String?,
        durationPlayedMs: Long
    ) {
        if (songId.isNullOrBlank() || title.isNullOrBlank() || durationPlayedMs < MIN_VALID_PLAY_MS) {
            return
        }
        val cleanArtist = artistName?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
        val cleanAlbum = albumName?.takeIf { it.isNotBlank() } ?: ""
        val entity = PlayEventEntity(
            songId = songId,
            title = title,
            artistName = cleanArtist,
            albumName = cleanAlbum,
            imageUrl = imageUrl.orEmpty(),
            durationPlayedMs = durationPlayedMs.coerceAtMost(30 * 60 * 1000L),
            playedAtMs = System.currentTimeMillis()
        )
        runCatching {
            getDb(context).playEventsDao().insert(entity)
        }
    }

    fun getAllEvents(context: Context): List<PlayEventEntity> {
        return runCatching { getDb(context).playEventsDao().getAll() }.getOrDefault(emptyList())
    }

    fun replaceAllEvents(context: Context, events: List<PlayEventEntity>) {
        runCatching {
            val dao = getDb(context).playEventsDao()
            dao.clearAll()
            dao.insertAll(events.map { it.copy(id = 0L) })
        }
    }

    fun getSummary(context: Context, period: Period): StatsSummary {
        return aggregate(getAllEvents(context), period, System.currentTimeMillis())
    }

    fun clearStats(context: Context) {
        runCatching { getDb(context).playEventsDao().clearAll() }
    }

    fun formatDurationHuman(ms: Long): String {
        val totalMinutes = (ms / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0 -> "${hours}h ${mins}m"
            totalMinutes > 0 -> "${mins}m"
            ms > 0 -> "<1m"
            else -> "0m"
        }
    }

    /** Pure JVM aggregation helper for deterministic testing and fast UI updates. */
    fun aggregate(
        events: List<PlayEventEntity>,
        period: Period,
        nowMs: Long = System.currentTimeMillis()
    ): StatsSummary {
        val cutoff = period.windowMs?.let { nowMs - it } ?: Long.MIN_VALUE
        val filtered = events.filter { it.playedAtMs >= cutoff }

        if (filtered.isEmpty()) {
            return StatsSummary(
                period = period,
                totalPlayCount = 0,
                totalListeningMs = 0L,
                uniqueSongs = 0,
                uniqueArtists = 0,
                peakTimeOfDay = "—",
                topSongs = emptyList(),
                topArtists = emptyList(),
                topAlbums = emptyList()
            )
        }

        val totalMs = filtered.sumOf { it.durationPlayedMs }

        val songBuckets = filtered.groupBy { it.songId }
        val topSongs = songBuckets.values.map { list ->
            val first = list.first()
            val cleanArtist = list.firstOrNull {
                it.artistName.isNotBlank() &&
                    !it.artistName.equals("Unknown Artist", ignoreCase = true) &&
                    !it.artistName.contains(" plays |", ignoreCase = true)
            }?.artistName ?: "Artist"
            RankedSong(
                songId = first.songId,
                title = first.title,
                artistName = cleanArtist,
                imageUrl = list.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl.orEmpty(),
                playCount = list.size,
                totalMs = list.sumOf { it.durationPlayedMs }
            )
        }.sortedWith(compareByDescending<RankedSong> { it.playCount }.thenByDescending { it.totalMs })
            .take(15)

        val artistMap = LinkedHashMap<String, MutableList<PlayEventEntity>>()
        for (ev in filtered) {
            val rawArtist = ev.artistName.trim()
            if (rawArtist.isBlank() ||
                rawArtist.equals("Unknown Artist", ignoreCase = true) ||
                rawArtist.contains(" plays |", ignoreCase = true)
            ) {
                continue
            }
            val primaryArtist = rawArtist.split(',').firstOrNull()?.trim().orEmpty()
                .ifBlank { rawArtist }
            artistMap.getOrPut(primaryArtist) { ArrayList() }.add(ev)
        }
        val topArtists = artistMap.entries.map { (name, list) ->
            RankedGroup(
                name = name,
                imageUrl = list.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl.orEmpty(),
                playCount = list.size,
                totalMs = list.sumOf { it.durationPlayedMs }
            )
        }.sortedWith(compareByDescending<RankedGroup> { it.playCount }.thenByDescending { it.totalMs })
            .take(10)

        val topAlbums = filtered.filter { it.albumName.isNotBlank() }
            .groupBy { it.albumName }
            .entries.map { (name, list) ->
                RankedGroup(
                    name = name,
                    imageUrl = list.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl.orEmpty(),
                    playCount = list.size,
                    totalMs = list.sumOf { it.durationPlayedMs }
                )
            }
            .sortedWith(compareByDescending<RankedGroup> { it.playCount }.thenByDescending { it.totalMs })
            .take(10)

        // Peak listening time bucket
        val buckets = IntArray(4) // 0=Morning, 1=Afternoon, 2=Evening, 3=Night
        val cal = Calendar.getInstance()
        for (ev in filtered) {
            cal.timeInMillis = ev.playedAtMs
            val h = cal.get(Calendar.HOUR_OF_DAY)
            val idx = when (h) {
                in 5..11 -> 0
                in 12..16 -> 1
                in 17..21 -> 2
                else -> 3
            }
            buckets[idx]++
        }
        val peakIdx = buckets.indices.maxByOrNull { buckets[it] } ?: 2
        val peakLabel = when (peakIdx) {
            0 -> "Morning"
            1 -> "Afternoon"
            2 -> "Evening"
            else -> "Late Night"
        }

        return StatsSummary(
            period = period,
            totalPlayCount = filtered.size,
            totalListeningMs = totalMs,
            uniqueSongs = songBuckets.size,
            uniqueArtists = artistMap.size,
            peakTimeOfDay = peakLabel,
            topSongs = topSongs,
            topArtists = topArtists,
            topAlbums = topAlbums
        )
    }

    /** Renders and shares a 1080x1350 Melotune Wrapped poster PNG via FileProvider. */
    fun shareWrappedCard(context: Context, summary: StatsSummary) {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(Color.rgb(16, 62, 42), Color.rgb(14, 24, 32), Color.rgb(8, 10, 14)),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 255, 255, 255) }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(65, 255, 255, 255)
        }
        val frame = RectF(52f, 52f, w - 52f, h - 52f)
        canvas.drawRoundRect(frame, 48f, 48f, cardPaint)
        canvas.drawRoundRect(frame, 48f, 48f, strokePaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(122, 242, 166)
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val heroPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 72f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 255, 255, 255)
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var y = 148f
        canvas.drawText("MELOTUNE WRAPPED · ${summary.period.label.uppercase(Locale.US)}", 96f, y, titlePaint)
        y += 96f
        canvas.drawText(formatDurationHuman(summary.totalListeningMs), 96f, y, heroPaint)
        y += 48f
        canvas.drawText(
            "${summary.totalPlayCount} plays · ${summary.uniqueSongs} songs · ${summary.uniqueArtists} artists",
            96f,
            y,
            sectionPaint
        )

        y += 108f
        val topArtist = summary.topArtists.firstOrNull()?.name ?: "—"
        canvas.drawText("TOP ARTIST", 96f, y, titlePaint)
        y += 54f
        canvas.drawText(topArtist.take(28), 96f, y, valuePaint)

        y += 96f
        val topSong = summary.topSongs.firstOrNull()?.let { "${it.title} (${it.playCount}x)" } ?: "—"
        canvas.drawText("MOST PLAYED SONG", 96f, y, titlePaint)
        y += 54f
        canvas.drawText(topSong.take(32), 96f, y, valuePaint)

        y += 96f
        canvas.drawText("TOP TRACKS", 96f, y, titlePaint)
        summary.topSongs.take(5).forEachIndexed { idx, song ->
            y += 54f
            canvas.drawText("${idx + 1}. ${song.title.take(30)} — ${song.playCount} plays", 96f, y, sectionPaint)
        }

        y = h - 108f
        canvas.drawText("Peak vibe: ${summary.peakTimeOfDay}  ·  Melotune", 96f, y, sectionPaint)

        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        val out = File(dir, "melotune_wrapped_${System.currentTimeMillis()}.png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        bmp.recycle()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "My Melotune Wrapped (${summary.period.label}): ${formatDurationHuman(summary.totalListeningMs)}, Top Artist: $topArtist"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Melotune Wrapped"))
    }
}
