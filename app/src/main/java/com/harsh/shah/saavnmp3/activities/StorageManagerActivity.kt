package com.harsh.shah.saavnmp3.activities

import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.text.format.Formatter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.harsh.shah.saavnmp3.databinding.ActivityStorageManagerBinding
import com.harsh.shah.saavnmp3.utils.PlaybackLogCollector
import com.harsh.shah.saavnmp3.utils.ThemeManager
import java.io.File

class StorageManagerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStorageManagerBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityStorageManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.backButton.setOnClickListener { finish() }

        binding.clearAudioCacheBtn.setOnClickListener {
            clearAudioCache()
        }

        binding.clearImageCacheBtn.setOnClickListener {
            clearImageCache()
        }

        binding.manageDownloadsBtn.setOnClickListener {
            startActivity(Intent(this, DownloadManagerActivity::class.java))
        }

        binding.clearLogsBtn.setOnClickListener {
            PlaybackLogCollector.clear()
            Toast.makeText(this, "Playback logs cleared", Toast.LENGTH_SHORT).show()
            refreshStorageBreakdown()
        }

        binding.clearAllCacheBtn.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("Clear All Cache?")
                .setMessage("This clears cached audio streams, artwork thumbnails, and diagnostic logs. Your playlists and downloaded songs will stay intact.")
                .setPositiveButton("Clear Cache") { _, _ ->
                    clearAllCaches()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        refreshStorageBreakdown()
    }

    override fun onResume() {
        super.onResume()
        refreshStorageBreakdown()
    }

    private fun refreshStorageBreakdown() {
        Thread {
            val imageCacheDir = File(cacheDir, "image_manager_disk_cache")
            val imageBytes = dirSize(imageCacheDir)
            val totalCacheBytes = dirSize(cacheDir) + (externalCacheDir?.let { dirSize(it) } ?: 0L)
            val audioCacheBytes = (totalCacheBytes - imageBytes).coerceAtLeast(0L)

            val downloadsDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                "Melotune"
            )
            val (downloadBytes, downloadCount) = countAudioFiles(downloadsDir)

            val backupDir = File(filesDir, "auto_backups")
            val otherBytes = dirSize(backupDir)

            val totalBytes = audioCacheBytes + imageBytes + downloadBytes + otherBytes
            val progressPct = if (totalBytes <= 0L) 0 else {
                ((audioCacheBytes + imageBytes).toDouble() / totalBytes.toDouble() * 100.0)
                    .toInt()
                    .coerceIn(5, 100)
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                binding.totalStorageText.text = Formatter.formatShortFileSize(this, totalBytes)
                binding.storageProgress.progress = progressPct
                binding.audioCacheSize.text = Formatter.formatShortFileSize(this, audioCacheBytes)
                binding.imageCacheSize.text = Formatter.formatShortFileSize(this, imageBytes)
                val trackLabel = if (downloadCount == 1) "1 track" else "$downloadCount tracks"
                binding.downloadsSizeText.text = "$trackLabel · ${Formatter.formatShortFileSize(this, downloadBytes)}"
                binding.otherDataSizeText.text = Formatter.formatShortFileSize(this, otherBytes)
            }
        }.start()
    }

    private fun clearAudioCache() {
        Thread {
            val imageCacheDir = File(cacheDir, "image_manager_disk_cache")
            cacheDir.listFiles()?.forEach { child ->
                if (child.absolutePath != imageCacheDir.absolutePath) {
                    child.deleteRecursively()
                }
            }
            externalCacheDir?.deleteRecursively()
            runOnUiThread {
                Toast.makeText(this, "Audio cache cleared", Toast.LENGTH_SHORT).show()
                refreshStorageBreakdown()
            }
        }.start()
    }

    private fun clearImageCache() {
        Glide.get(this).clearMemory()
        Thread {
            Glide.get(this).clearDiskCache()
            File(cacheDir, "image_manager_disk_cache").deleteRecursively()
            runOnUiThread {
                Toast.makeText(this, "Image cache cleared", Toast.LENGTH_SHORT).show()
                refreshStorageBreakdown()
            }
        }.start()
    }

    private fun clearAllCaches() {
        Glide.get(this).clearMemory()
        Thread {
            Glide.get(this).clearDiskCache()
            cacheDir.deleteRecursively()
            cacheDir.mkdirs()
            externalCacheDir?.deleteRecursively()
            PlaybackLogCollector.clear()
            runOnUiThread {
                Toast.makeText(this, "All caches cleared", Toast.LENGTH_SHORT).show()
                refreshStorageBreakdown()
            }
        }.start()
    }

    private fun dirSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        file.listFiles()?.forEach { child ->
            total += dirSize(child)
        }
        return total
    }

    private fun countAudioFiles(dir: File?): Pair<Long, Int> {
        if (dir == null || !dir.exists()) return 0L to 0
        var bytes = 0L
        var count = 0
        dir.walkTopDown().forEach { f ->
            if (f.isFile) {
                bytes += f.length()
                count++
            }
        }
        return bytes to count
    }
}
