package com.harsh.shah.saavnmp3.activities

import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.harsh.shah.saavnmp3.adapters.ActivityDownloadManagerListAdapter
import com.harsh.shah.saavnmp3.databinding.ActivityDownloadManagerBinding
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader
import com.harsh.shah.saavnmp3.utils.attachSnapHelper
import android.content.Intent
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DownloadManagerActivity : AppCompatActivity() {
    private var binding: ActivityDownloadManagerBinding? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityDownloadManagerBinding.inflate(layoutInflater)
        setContentView(binding!!.getRoot())

        val widthDp = resources.configuration.screenWidthDp
        val spanCount = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || widthDp >= 600) {
            maxOf(2, if (widthDp > 0) widthDp / 320 else 2)
        } else {
            1
        }
        binding!!.recyclerView.setLayoutManager(GridLayoutManager(this, spanCount))
        val tracksList = mutableListOf<TrackDownloader.DownloadedTrack>()
        val adapter = ActivityDownloadManagerListAdapter(tracksList)
        binding!!.recyclerView.setAdapter(adapter)

        lifecycleScope.launch(Dispatchers.IO) {
            val tracks = TrackDownloader.getDownloadedTracks(this@DownloadManagerActivity)
                .filterNotNull()
            withContext(Dispatchers.Main) {
                tracksList.clear()
                tracksList.addAll(tracks)
                adapter.notifyDataSetChanged()

                binding!!.btnPlayAllDownloads?.setOnClickListener {
                    val playable = tracksList.filter { !it.trackUID.isNullOrBlank() || it.file != null }
                    if (playable.isEmpty()) {
                        Toast.makeText(this@DownloadManagerActivity, "No downloaded tracks available", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val ids = playable.mapNotNull { it.trackUID ?: it.title }
                    MusicPlayerManager.trackQueue = ArrayList(ids)
                    MusicPlayerManager.track_position = 0
                    MusicPlayerManager.MUSIC_ID = ids[0]
                    startActivity(
                        Intent(this@DownloadManagerActivity, MusicOverviewActivity::class.java)
                            .putExtra("id", ids[0])
                    )
                }
            }
        }
    }

    fun backPress(view: View?) {
        finish()
    }
}
