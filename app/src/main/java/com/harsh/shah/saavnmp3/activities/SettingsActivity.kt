package com.harsh.shah.saavnmp3.activities

import android.content.Context
import android.content.DialogInterface
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.RadioGroup
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.harsh.shah.saavnmp3.BaseApplicationClass
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.databinding.ActivitySettingsBinding
import com.harsh.shah.saavnmp3.databinding.DialogServerSettingsBinding
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.ServerConfig
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.customview.MaterialCustomSwitch.OnCheckChangeListener
import com.harsh.shah.saavnmp3.utils.AutoBackupManager
import com.harsh.shah.saavnmp3.utils.EqualizerSheetHelper
import com.harsh.shah.saavnmp3.utils.MiniPlayerHelper
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.PlaybackLogCollector
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.UpdateUtil
import com.harsh.shah.saavnmp3.audio.DspEqualizerAudioProcessor
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.core.content.edit
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.harsh.shah.saavnmp3.databinding.SleepTimerBottomSheetBinding
import com.harsh.shah.saavnmp3.utils.SleepTimerManager
import android.widget.Toast
import org.json.JSONObject

class SettingsActivity : AppCompatActivity() {
    var binding: ActivitySettingsBinding? = null
    private var pendingAutoEqCallback: ((String) -> Unit)? = null
    private val autoEqFileLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            val callback = pendingAutoEqCallback
            pendingAutoEqCallback = null
            if (uri != null && callback != null) {
                val content = EqualizerSheetHelper.readTextFromUri(this, uri)
                if (!content.isNullOrBlank()) {
                    callback(content)
                    updateAudioDspSummaries()
                } else {
                    Toast.makeText(this, "Selected file is empty or unreadable", Toast.LENGTH_SHORT).show()
                }
            }
        }
    private val fullBackupExportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                AutoBackupManager.exportToUri(this, uri)
                    .onSuccess {
                        updateBackupAndStorageSummaries()
                        Toast.makeText(this, "Full backup exported cleanly", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(this, "Export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    private val fullBackupImportLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                AutoBackupManager.importFromUri(this, uri)
                    .onSuccess {
                        updateBackupAndStorageSummaries()
                        updateAudioDspSummaries()
                        Toast.makeText(this, "Full backup restored", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(this, "Restore failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(null)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding!!.getRoot())
        MiniPlayerHelper.initMiniPlayer(this)
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.setup(
            this,
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.Tab.SETTINGS
        )
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(this)
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.registerTabBackToHome(this)
        com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvOverscanIfNeeded(binding!!.getRoot())
        if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this)) {
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.requestInitialFocus(binding!!.getRoot())
        }
        binding!!.toolbar.setNavigationOnClickListener { finish() }
        val settingsSharedPrefManager = SettingsSharedPrefManager(this)
        val sharedPreferenceManager: SharedPreferenceManager =
            SharedPreferenceManager.getInstance(this)

        // Initialize switch states before listeners
        binding!!.storeInCache.setChecked(settingsSharedPrefManager.storeInCache)
        binding!!.playInBackground?.setChecked(settingsSharedPrefManager.playInBackground)

        binding!!.storeInCache.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                settingsSharedPrefManager.storeInCache = isChecked
            }
        })
        binding!!.playInBackground?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                settingsSharedPrefManager.playInBackground = isChecked
            }
        })

        // Autoplay Recommendations Switch
        binding!!.autoplaySwitch?.setChecked(sharedPreferenceManager.isAutoplayEnabled)
        binding!!.autoplaySwitch?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                sharedPreferenceManager.isAutoplayEnabled = isChecked
            }
        })

        // Player Gestures Switch
        binding!!.playerGestures?.setChecked(settingsSharedPrefManager.gesturesEnabled)
        binding!!.playerGestures?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                settingsSharedPrefManager.gesturesEnabled = isChecked
            }
        })

        // Tap Album to Toggle Lyrics Switch
        binding!!.tapAlbumLyricsToggle?.setChecked(settingsSharedPrefManager.tapAlbumLyricsToggle)
        binding!!.tapAlbumLyricsToggle?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                settingsSharedPrefManager.tapAlbumLyricsToggle = isChecked
            }
        })

        // Skip Silence Switch
        binding!!.skipSilenceSwitch?.setChecked(MusicPlayerManager.isSkipSilenceEnabled())
        binding!!.skipSilenceSwitch?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                MusicPlayerManager.setSkipSilenceEnabled(isChecked)
            }
        })

        // Loudness Normalization Switch
        binding!!.loudnessNormalizationSwitch?.setChecked(MusicPlayerManager.isLoudnessNormalizationEnabled())
        binding!!.loudnessNormalizationSwitch?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                MusicPlayerManager.setLoudnessNormalizationEnabled(isChecked)
            }
        })

        // Crossfade duration picker
        updateAudioDspSummaries()
        binding!!.crossfadeSetting?.setOnClickListener {
            showCrossfadePickerDialog()
        }

        // 10-band Studio EQ & AutoEQ Launcher
        binding!!.equalizerSetting?.setOnClickListener {
            openEqualizerSheet()
        }

        // Server & API failover
        binding!!.autoServerFailover?.setChecked(ServerConfig.isAutoFailoverEnabled(this))
        binding!!.autoServerFailover?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                ServerConfig.setAutoFailoverEnabled(this@SettingsActivity, isChecked)
                updateServerSettingsSummary()
            }
        })
        binding!!.serverSettings?.setOnClickListener {
            showServerSettingsDialog()
        }
        updateServerSettingsSummary()

        // Autoplay on Android Auto connect
        binding!!.autoplayOnCarConnect?.setChecked(settingsSharedPrefManager.autoplayOnCarConnect)
        binding!!.autoplayOnCarConnect?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                settingsSharedPrefManager.autoplayOnCarConnect = isChecked
            }
        })

        // Sleep Timer Launcher
        updateSleepTimerText()
        binding!!.sleepTimerSetting?.setOnClickListener {
            showSleepTimerBottomSheet()
        }

        // Theme Mode (System, Dark, Light)
        val themeCheckedId = if (settingsSharedPrefManager.theme == "dark") R.id.dark
            else if (settingsSharedPrefManager.theme == "light") R.id.light
            else R.id.system
        binding!!.themeChipGroup.check(themeCheckedId)
        binding!!.themeChipGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val newTheme = if (checkedId == R.id.dark) "dark" else if (checkedId == R.id.light) "light" else "system"
            if (settingsSharedPrefManager.theme != newTheme) {
                settingsSharedPrefManager.theme = newTheme
                ThemeManager.setThemeMode(this, newTheme)
                BaseApplicationClass.updateTheme()
            }
        }

        // Dynamic Color (Material You)
        val isDynamic = ThemeManager.isDynamicColorEnabled(this)
        binding?.dynamicColorSwitch?.setChecked(isDynamic)
        binding?.paletteSection?.visibility = if (isDynamic) View.GONE else View.VISIBLE
        binding?.dynamicColorSwitch?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                if (ThemeManager.isDynamicColorEnabled(this@SettingsActivity) != isChecked) {
                    ThemeManager.setDynamicColorEnabled(this@SettingsActivity, isChecked)
                    binding?.paletteSection?.visibility = if (isChecked) View.GONE else View.VISIBLE
                    recreate()
                }
            }
        })

        // Palette Selector
        val currentPalette = ThemeManager.getThemePalette(this)
        when (currentPalette) {
            "ocean" -> binding?.paletteChipGroup?.check(R.id.palette_ocean)
            "purple" -> binding?.paletteChipGroup?.check(R.id.palette_purple)
            "crimson" -> binding?.paletteChipGroup?.check(R.id.palette_crimson)
            "amber" -> binding?.paletteChipGroup?.check(R.id.palette_amber)
            else -> binding?.paletteChipGroup?.check(R.id.palette_emerald)
        }
        binding?.paletteChipGroup?.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                val newPalette = when (checkedIds[0]) {
                    R.id.palette_ocean -> "ocean"
                    R.id.palette_purple -> "purple"
                    R.id.palette_crimson -> "crimson"
                    R.id.palette_amber -> "amber"
                    else -> "emerald"
                }
                if (ThemeManager.getThemePalette(this) != newPalette) {
                    ThemeManager.setThemePalette(this, newPalette)
                    recreate()
                }
            }
        }

        // AMOLED Pure Black
        binding?.amoledSwitch?.setChecked(ThemeManager.isAmoledEnabled(this))
        binding?.amoledSwitch?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                if (ThemeManager.isAmoledEnabled(this@SettingsActivity) != isChecked) {
                    ThemeManager.setAmoledEnabled(this@SettingsActivity, isChecked)
                    recreate()
                }
            }
        })

        binding!!.bentoEqualizer?.setOnClickListener {
            com.harsh.shah.saavnmp3.utils.EqualizerSheetHelper.show(this)
        }
        binding!!.bentoDownloads?.setOnClickListener {
            startActivity(Intent(this, DownloadManagerActivity::class.java))
        }
        binding!!.bentoStats?.setOnClickListener {
            startActivity(Intent(this, ListeningStatsActivity::class.java))
        }
        binding!!.bentoBackup?.setOnClickListener {
            showFullBackupOptionsDialog()
        }

        binding!!.storageManagerSetting?.setOnClickListener {
            startActivity(Intent(this, StorageManagerActivity::class.java))
        }
        binding!!.downloadsSetting?.setOnClickListener {
            startActivity(Intent(this, DownloadManagerActivity::class.java))
        }
        binding!!.statsWrappedSetting?.setOnClickListener {
            startActivity(Intent(this, ListeningStatsActivity::class.java))
        }
        binding!!.autoBackupSwitch?.setChecked(AutoBackupManager.isAutoBackupEnabled(this))
        binding!!.autoBackupSwitch?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                AutoBackupManager.setAutoBackupEnabled(this@SettingsActivity, isChecked)
            }
        })
        binding!!.fullBackupSetting?.setOnClickListener {
            showFullBackupOptionsDialog()
        }
        binding!!.autoUpdateSwitch?.setChecked(UpdateUtil.isAutoCheckEnabled(this))
        binding!!.autoUpdateSwitch?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                UpdateUtil.setAutoCheckEnabled(this@SettingsActivity, isChecked)
            }
        })
        binding!!.checkUpdatesSetting?.setOnClickListener {
            UpdateUtil.checkForUpdates(this, showToasts = true)
        }
        binding!!.playbackDiagnosticsSetting?.setOnClickListener {
            showDiagnosticsDialog()
        }
        binding!!.aboutMelotuneSetting.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
        updateBackupAndStorageSummaries()
        try {
            val versionName = packageManager.getPackageInfo(packageName, 0).versionName
            binding!!.appVersionText.text = "Version $versionName"
        } catch (_: Exception) {
            binding!!.appVersionText.text = "Version info"
        }
    }

    private fun updateSleepTimerText() {
        if (SleepTimerManager.isTimerActive) {
            binding!!.sleepTimerStatusText?.text = "Timer active: ${SleepTimerManager.getFormattedRemainingTime()} remaining"
        } else {
            binding!!.sleepTimerStatusText?.text = "Automatically stop music when you fall asleep."
        }
    }

    private fun showSleepTimerBottomSheet() {
        val bottomSheet = BottomSheetDialog(this, R.style.MyBottomSheetDialogTheme)
        val sheetBinding = SleepTimerBottomSheetBinding.inflate(layoutInflater)
        bottomSheet.setContentView(sheetBinding.root)

        fun refreshTimerUI() {
            if (SleepTimerManager.isTimerActive) {
                sheetBinding.activeTimerCard.visibility = View.VISIBLE
                sheetBinding.remainingTimeText.text = SleepTimerManager.getFormattedRemainingTime()
            } else {
                sheetBinding.activeTimerCard.visibility = View.GONE
            }
            updateSleepTimerText()
        }

        refreshTimerUI()

        val timerListener = object : SleepTimerManager.SleepTimerListener {
            override fun onTimerTick(remainingSeconds: Long) {
                sheetBinding.remainingTimeText.text = SleepTimerManager.getFormattedRemainingTime()
                updateSleepTimerText()
            }

            override fun onTimerFinished() {
                refreshTimerUI()
            }

            override fun onTimerCancelled() {
                refreshTimerUI()
            }
        }

        SleepTimerManager.addListener(timerListener)
        bottomSheet.setOnDismissListener {
            SleepTimerManager.removeListener(timerListener)
        }

        sheetBinding.timerOption15.setOnClickListener {
            SleepTimerManager.startTimer(15)
            refreshTimerUI()
        }
        sheetBinding.timerOption30.setOnClickListener {
            SleepTimerManager.startTimer(30)
            refreshTimerUI()
        }
        sheetBinding.timerOption45.setOnClickListener {
            SleepTimerManager.startTimer(45)
            refreshTimerUI()
        }
        sheetBinding.timerOption60.setOnClickListener {
            SleepTimerManager.startTimer(60)
            refreshTimerUI()
        }
        sheetBinding.timerOptionEndOfTrack.setOnClickListener {
            SleepTimerManager.startEndOfTrackTimer()
            refreshTimerUI()
        }

        sheetBinding.btnAdd5.setOnClickListener {
            SleepTimerManager.addMinutes(5)
            refreshTimerUI()
        }

        sheetBinding.btnCancelTimer.setOnClickListener {
            SleepTimerManager.cancelTimer()
            refreshTimerUI()
            Toast.makeText(this, "Sleep timer turned off", Toast.LENGTH_SHORT).show()
        }

        bottomSheet.show()
    }

    @OptIn(UnstableApi::class)
    private fun updateAudioDspSummaries() {
        val cf = MusicPlayerManager.getCrossfadeSeconds()
        binding?.crossfadeStatusText?.text = if (cf <= 0) {
            "Off (Gapless transitions)"
        } else {
            "${cf}s smooth fade between tracks"
        }

        val eqLabel = when {
            !MusicPlayerManager.dspEnabled || MusicPlayerManager.eqPresetIndex == MusicPlayerManager.PRESET_OFF ->
                "Bypassed · Tap to customize 10-band EQ & AutoEQ"
            MusicPlayerManager.eqPresetIndex == MusicPlayerManager.PRESET_CUSTOM ->
                "Custom / AutoEQ · 10-band studio DSP active"
            else -> {
                val presetName = DspEqualizerAudioProcessor.Presets
                    .byId(MusicPlayerManager.eqPresetIndex)?.name ?: "Active"
                "Preset: $presetName"
            }
        }
        binding?.equalizerStatusText?.text = eqLabel
    }

    private fun showCrossfadePickerDialog() {
        val options = arrayOf(0, 2, 4, 6, 8, 10)
        val labels = options.map { if (it == 0) "Off (Gapless)" else "$it seconds" }.toTypedArray()
        val current = MusicPlayerManager.getCrossfadeSeconds()
        val checkedIdx = options.indexOfFirst { it == current }.coerceAtLeast(0)

        MaterialAlertDialogBuilder(this)
            .setTitle("Track Crossfade")
            .setSingleChoiceItems(labels, checkedIdx) { dialog, which ->
                MusicPlayerManager.setCrossfadeSeconds(options[which])
                updateAudioDspSummaries()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    @OptIn(UnstableApi::class)
    private fun openEqualizerSheet() {
        EqualizerSheetHelper.show(this) { onTextReady ->
            pendingAutoEqCallback = onTextReady
            runCatching {
                autoEqFileLauncher.launch("text/*")
            }.onFailure {
                pendingAutoEqCallback = null
                Toast.makeText(this, "File picker unavailable; use Paste AutoEQ text", Toast.LENGTH_SHORT).show()
            }
        }
        updateAudioDspSummaries()
    }

    private fun updateBackupAndStorageSummaries() {
        val lastMs = AutoBackupManager.getLastBackupTimestampMs(this)
        binding?.backupStatusText?.text = if (lastMs > 0L) {
            val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastMs))
            "Last auto-backup: $fmt · Tap to export or restore"
        } else {
            "Export or restore playlists, stats, EQ & settings"
        }

        Thread {
            val cacheBytes = dirSizeBytes(cacheDir)
            val audioCacheMb = cacheBytes / (1024.0 * 1024.0)
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    binding?.cacheSizeText?.text = String.format(
                        Locale.US,
                        "App & audio cache: %.1f MB · Tap to free storage",
                        audioCacheMb
                    )
                }
            }
        }.start()
    }

    private fun dirSizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { dirSizeBytes(it) } ?: 0L
    }

    private fun showFullBackupOptionsDialog() {
        val latestSnapshot = AutoBackupManager.getLatestLocalSnapshotFile(this)
        val options = mutableListOf(
            "Export Backup File (.json) — Save to Downloads / Drive",
            "Import Backup File (.json) — Restore from a file",
            "Save Local Safety Snapshot — Quick in-app recovery copy"
        )
        if (latestSnapshot != null) {
            val lastMs = AutoBackupManager.getLastBackupTimestampMs(this)
            val whenLabel = if (lastMs > 0L) {
                android.text.format.DateFormat.format("MMM d, h:mm a", lastMs).toString()
            } else {
                "Available"
            }
            options.add("Restore Last Local Snapshot ($whenLabel)")
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Backup & Restore")
            .setItems(options.toTypedArray()) { _, which ->
                when (which) {
                    0 -> fullBackupExportLauncher.launch("melotune_full_backup.json")
                    1 -> fullBackupImportLauncher.launch(arrayOf("application/json", "*/*"))
                    2 -> {
                        val file = AutoBackupManager.runAutoBackupIfDue(this, force = true)
                        updateBackupAndStorageSummaries()
                        if (file != null) {
                            MaterialAlertDialogBuilder(this)
                                .setTitle("Local Snapshot Saved")
                                .setMessage(
                                    "Your playlists, listening stats, equalizer presets, and settings are backed up.\n\n" +
                                        "Stored in: App internal storage (auto_backups/${file.name})\n\n" +
                                        "Use \"Restore Last Local Snapshot\" anytime to recover, or \"Export Backup File (.json)\" to save a copy to Downloads or Drive."
                                )
                                .setPositiveButton("OK", null)
                                .show()
                        } else {
                            Toast.makeText(this, "Could not save local snapshot", Toast.LENGTH_SHORT).show()
                        }
                    }
                    3 -> {
                        AutoBackupManager.restoreLatestLocalSnapshot(this)
                            .onSuccess {
                                Toast.makeText(this, "Restored from local snapshot", Toast.LENGTH_LONG).show()
                                recreate()
                            }
                            .onFailure {
                                Toast.makeText(this, "Restore failed: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showDiagnosticsDialog() {
        val report = PlaybackLogCollector.buildDiagnosticsReport(this)
        MaterialAlertDialogBuilder(this)
            .setTitle("Playback Diagnostics")
            .setMessage(report)
            .setPositiveButton("Copy Report") { _, _ ->
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Melotune Diagnostics", report))
                Toast.makeText(this, "Diagnostics copied to clipboard", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Share") { _, _ ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Melotune Playback Diagnostics")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                startActivity(Intent.createChooser(intent, "Share Diagnostics"))
            }
            .setNegativeButton("Clear Logs") { _, _ ->
                PlaybackLogCollector.clear()
                Toast.makeText(this, "Diagnostics cleared", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun updateServerSettingsSummary() {
        val primary = ServerConfig.getPrimaryBaseUrl(this)
        val backup = ServerConfig.getBackupBaseUrl(this)
        val auto = ServerConfig.isAutoFailoverEnabled(this)

        val summary = buildString {
            append(primary)
            if (backup != null) {
                append("\nBackup: ")
                append(backup)
            }
            append("\n")
            append(if (auto) "Automatic failover is on" else "Automatic failover is off")
        }
        binding?.serverStatusText?.text = summary
        binding?.autoServerFailover?.setChecked(auto)
    }

    private fun showServerSettingsDialog() {
        val dialogBinding = DialogServerSettingsBinding.inflate(layoutInflater)
        dialogBinding.primaryUrlInput.setText(ServerConfig.getPrimaryBaseUrl(this))
        dialogBinding.backupUrlInput.setText(ServerConfig.getBackupBaseUrl(this) ?: "")
        dialogBinding.autoFailoverSwitch.isChecked = ServerConfig.isAutoFailoverEnabled(this)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("API Server & Fallback")
            .setView(dialogBinding.root)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()

        fun showStatus(message: String, isError: Boolean) {
            dialogBinding.testStatusText.text = message
            val colorRes = if (isError) android.R.color.holo_red_dark
            else android.R.color.holo_green_dark
            dialogBinding.testStatusText.setTextColor(
                ContextCompat.getColor(this@SettingsActivity, colorRes)
            )
        }

        dialogBinding.resetServerButton.setOnClickListener {
            dialogBinding.primaryUrlInput.setText(ServerConfig.DEFAULT_BASE_URL)
            dialogBinding.backupUrlInput.setText(ServerConfig.DEFAULT_BACKUP_BASE_URL)
            dialogBinding.autoFailoverSwitch.isChecked = true
            dialogBinding.primaryUrlLayout.error = null
            dialogBinding.backupUrlLayout.error = null
            showStatus("Defaults restored. Tap Save to apply.", false)
        }

        dialogBinding.testServerButton.setOnClickListener {
            val url = dialogBinding.primaryUrlInput.text?.toString()
            val error = ServerConfig.validateBaseUrl(url)
            if (error != null) {
                dialogBinding.primaryUrlLayout.error = error
                return@setOnClickListener
            }
            dialogBinding.primaryUrlLayout.error = null
            showStatus("Testing ${ServerConfig.normalizeBaseUrl(url)} ...", false)

            ApiManager(this).testServer(
                url.orEmpty(),
                object : RequestNetwork.RequestListener {
                    override fun onResponse(
                        tag: String?,
                        response: String?,
                        responseHeaders: HashMap<String?, Any?>?
                    ) {
                        val ok = runCatching {
                            JSONObject(response.orEmpty()).optBoolean("success", false)
                        }.getOrDefault(false)
                        if (ok) {
                            showStatus("Connected successfully.", false)
                        } else {
                            showStatus("Server responded, but the API payload was not valid.", true)
                        }
                    }

                    override fun onErrorResponse(tag: String?, message: String?) {
                        showStatus("Connection failed: ${message ?: "unknown error"}", true)
                    }
                })
        }

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener {
                    val primaryError = ServerConfig.validateBaseUrl(
                        dialogBinding.primaryUrlInput.text?.toString()
                    )
                    if (primaryError != null) {
                        dialogBinding.primaryUrlLayout.error = primaryError
                        return@setOnClickListener
                    }

                    val backup = dialogBinding.backupUrlInput.text?.toString()?.trim().orEmpty()
                    val backupError = if (backup.isEmpty()) null
                    else ServerConfig.validateBaseUrl(backup)
                    if (backupError != null) {
                        dialogBinding.backupUrlLayout.error = backupError
                        return@setOnClickListener
                    }

                    ServerConfig.setPrimaryBaseUrl(
                        this,
                        dialogBinding.primaryUrlInput.text?.toString().orEmpty()
                    )
                    ServerConfig.setBackupBaseUrl(this, backup)
                    ServerConfig.setAutoFailoverEnabled(
                        this,
                        dialogBinding.autoFailoverSwitch.isChecked
                    )
                    updateServerSettingsSummary()
                    Toast.makeText(this, "Server settings saved", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
        }

        dialog.show()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(this)
    }

    override fun onResume() {
        super.onResume()
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.syncSelection(
            this,
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.Tab.SETTINGS
        )
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(this)
        updateSleepTimerText()
        updateServerSettingsSummary()
        MiniPlayerHelper.onActivityResume(this)
    }

    override fun onPause() {
        super.onPause()
        MiniPlayerHelper.onActivityPause(this)
    }

    fun backPress(view: View?) {
        finish()
    }

    private fun View.setNavigationOnClickListener(listener: View.OnClickListener) {
        (this as? com.google.android.material.appbar.MaterialToolbar)?.setNavigationOnClickListener(listener)
    }

    class SettingsSharedPrefManager(context: Context) {
        var sharedPreferences: SharedPreferences = context.getSharedPreferences("settings", MODE_PRIVATE)

        var downloadOverCellular: Boolean
            get() = true
            set(_) {}

        var highQualityTrack: Boolean
            get() = true
            set(_) {}

        var storeInCache: Boolean
            get() = sharedPreferences.getBoolean("store_in_cache", true)
            set(value) {
                sharedPreferences.edit { putBoolean("store_in_cache", value) }
            }

        var explicit: Boolean
            get() = true
            set(_) {}

        var playInBackground: Boolean
            get() = sharedPreferences.getBoolean("play_in_background", true)
            set(value) {
                sharedPreferences.edit { putBoolean("play_in_background", value) }
            }

        var downloadFormat: String
            get() = sharedPreferences.getString("download_format", "m4a") ?: "m4a"
            set(value) {
                sharedPreferences.edit { putString("download_format", value) }
            }

        var theme: String?
            get() = sharedPreferences.getString("theme", "system")
            set(theme) {
                sharedPreferences.edit { putString("theme", theme) }
            }

        var gesturesEnabled: Boolean
            get() = sharedPreferences.getBoolean("player_gestures", true)
            set(value) {
                sharedPreferences.edit { putBoolean("player_gestures", value) }
            }

        var tapAlbumLyricsToggle: Boolean
            get() = sharedPreferences.getBoolean("tap_album_lyrics_toggle", true)
            set(value) {
                sharedPreferences.edit { putBoolean("tap_album_lyrics_toggle", value) }
            }

        var autoplayOnCarConnect: Boolean
            get() = sharedPreferences.getBoolean("autoplay_on_car_connect", false)
            set(value) {
                sharedPreferences.edit { putBoolean("autoplay_on_car_connect", value) }
            }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(this) &&
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.handleMediaKeyEvent(
                event, com.harsh.shah.saavnmp3.utils.MusicPlayerManager.player
            )
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
