package com.harsh.shah.saavnmp3.activities

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.android.material.card.MaterialCardView
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.databinding.ActivityListeningStatsBinding
import com.harsh.shah.saavnmp3.utils.ListeningStatsManager
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import kotlin.math.roundToInt

class ListeningStatsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityListeningStatsBinding
    private var currentPeriod = ListeningStatsManager.Period.WEEK
    private var latestSummary: ListeningStatsManager.StatsSummary? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityListeningStatsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.harsh.shah.saavnmp3.utils.EdgeToEdgeHelper.enableTransparentSystemBars(this)
        com.harsh.shah.saavnmp3.utils.EdgeToEdgeHelper.applySystemBarPadding(
            topView = binding.toolbar,
            bottomView = (binding.statsTopSongsContainer.parent as? View)
        )

        binding.backBtn.setOnClickListener { finish() }

        val shareAction = View.OnClickListener {
            val summary = latestSummary
            if (summary == null || summary.totalPlayCount == 0) {
                Toast.makeText(this, "Listen to a few tracks first to share Wrapped", Toast.LENGTH_SHORT).show()
            } else {
                runCatching {
                    ListeningStatsManager.shareWrappedCard(this, summary)
                }.onFailure { err ->
                    Toast.makeText(this, "Share failed: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
        binding.shareWrappedBtn.setOnClickListener(shareAction)
        binding.shareWrappedIconBtn.setOnClickListener(shareAction)

        binding.statsPeriodGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val checked = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            currentPeriod = when (checked) {
                R.id.chip_period_month -> ListeningStatsManager.Period.MONTH
                R.id.chip_period_all -> ListeningStatsManager.Period.ALL_TIME
                else -> ListeningStatsManager.Period.WEEK
            }
            renderStats()
        }

        renderStats()
    }

    private fun renderStats() {
        val summary = ListeningStatsManager.getSummary(this, currentPeriod)
        latestSummary = summary

        binding.statsTotalTimeText.text = ListeningStatsManager.formatDurationHuman(summary.totalListeningMs)
        val playsWord = if (summary.totalPlayCount == 1) "play" else "plays"
        val songsWord = if (summary.uniqueSongs == 1) "song" else "songs"
        val artistsWord = if (summary.uniqueArtists == 1) "artist" else "artists"
        binding.statsCountsText.text =
            "${summary.totalPlayCount} $playsWord · ${summary.uniqueSongs} $songsWord · ${summary.uniqueArtists} $artistsWord"
        binding.statsTopArtistText.text = summary.topArtists.firstOrNull()?.name ?: "—"
        binding.statsPeakTimeText.text = summary.peakTimeOfDay

        if (summary.topArtists.isEmpty()) {
            binding.statsArtistsListText.text = "Play songs to unlock your top artists."
        } else {
            binding.statsArtistsListText.text = summary.topArtists
                .mapIndexed { idx, a ->
                    val artistPlayLabel = if (a.playCount == 1) "play" else "plays"
                    "${idx + 1}. ${a.name} — ${a.playCount} $artistPlayLabel (${ListeningStatsManager.formatDurationHuman(a.totalMs)})"
                }
                .joinToString("\n")
        }

        binding.statsTopSongsContainer.removeAllViews()
        binding.statsEmptyHint.visibility = if (summary.topSongs.isEmpty()) View.VISIBLE else View.GONE

        val density = resources.displayMetrics.density
        val padPx = (10 * density).roundToInt()
        val artPx = (48 * density).roundToInt()
        val marginBotPx = (8 * density).roundToInt()
        val queueIds = summary.topSongs.map { it.songId }

        summary.topSongs.forEachIndexed { idx, song ->
            val card = MaterialCardView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = marginBotPx
                }
                radius = 14f * density
                cardElevation = 0f
                strokeWidth = 0
                isClickable = true
                isFocusable = true
                setCardBackgroundColor(resources.getColor(R.color.surfaceContainerLow, theme))
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(padPx, padPx, padPx, padPx)
            }

            val rankTv = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams((28 * density).roundToInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
                text = "#${idx + 1}"
                setTextColor(resources.getColor(R.color.green, theme))
                textSize = 13f
            }

            val coverCard = MaterialCardView(this).apply {
                layoutParams = LinearLayout.LayoutParams(artPx, artPx)
                radius = 10f * density
                cardElevation = 0f
                strokeWidth = 0
                setCardBackgroundColor(resources.getColor(R.color.surfaceContainerHigh, theme))
            }
            val cover = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            coverCard.addView(cover)
            Glide.with(this)
                .load(song.imageUrl.ifBlank { null })
                .placeholder(R.drawable.baseline_album_24)
                .error(R.drawable.baseline_album_24)
                .into(cover)

            val meta = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = padPx
                }
                orientation = LinearLayout.VERTICAL
            }
            val titleTv = TextView(this).apply {
                text = song.title
                maxLines = 1
                setTextColor(resources.getColor(R.color.textMain, theme))
                textSize = 14f
            }
            val songPlayLabel = if (song.playCount == 1) "play" else "plays"
            val subTv = TextView(this).apply {
                text = "${song.artistName} · ${song.playCount} $songPlayLabel (${ListeningStatsManager.formatDurationHuman(song.totalMs)})"
                maxLines = 1
                setTextColor(resources.getColor(R.color.textSec, theme))
                textSize = 11f
            }
            meta.addView(titleTv)
            meta.addView(subTv)

            row.addView(rankTv)
            row.addView(coverCard)
            row.addView(meta)
            card.addView(row)

            card.setOnClickListener {
                MusicPlayerManager.beginUserSelection(song.songId, queueIds, idx)
                startActivity(
                    Intent(this, MusicOverviewActivity::class.java)
                        .putExtra("id", song.songId)
                )
            }
            binding.statsTopSongsContainer.addView(card)
        }
    }
}
