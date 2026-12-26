package com.harsh.shah.saavnmp3.fragments

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.harsh.shah.saavnmp3.activities.*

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

class SettingsFragment : Fragment() {
    var binding: ActivitySettingsBinding? = null
    private var pendingAutoEqCallback: ((String) -> Unit)? = null
    private val autoEqFileLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            val callback = pendingAutoEqCallback
            pendingAutoEqCallback = null
            if (uri != null && callback != null) {
                val content = EqualizerSheetHelper.readTextFromUri(requireActivity() as androidx.appcompat.app.AppCompatActivity, uri)
                if (!content.isNullOrBlank()) {
                    callback(content)
                    updateAudioDspSummaries()
                } else {
                    Toast.makeText(requireContext(), "Selected file is empty or unreadable", Toast.LENGTH_SHORT).show()
                }
            }
        }
    private val fullBackupExportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                AutoBackupManager.exportToUri(requireContext(), uri)
                    .onSuccess {
                        updateBackupAndStorageSummaries()
                        Toast.makeText(requireContext(), "Full backup exported cleanly", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(requireContext(), "Export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    private val fullBackupImportLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                AutoBackupManager.importFromUri(requireContext(), uri)
                    .onSuccess {
                        updateBackupAndStorageSummaries()
                        updateAudioDspSummaries()
                        Toast.makeText(requireContext(), "Full backup restored", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(requireContext(), "Restore failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = ActivitySettingsBinding.inflate(inflater, container, false)
        return binding!!.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val toolbar = binding!!.root.findViewById<View>(R.id.toolbar)
        if (activity is MainActivity) {
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.detachEmbeddedChrome(this, binding!!.root, toolbar)
        } else {
            val host = requireActivity() as androidx.appcompat.app.AppCompatActivity
            com.harsh.shah.saavnmp3.utils.EdgeToEdgeHelper.enableForTabScreen(
                host,
                toolbar,
                binding!!.root.findViewById(R.id.bottom_nav)
            )
            MiniPlayerHelper.initMiniPlayer(host)
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.setup(
                host,
                com.harsh.shah.saavnmp3.utils.BottomNavHelper.Tab.SETTINGS
            )
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(host)
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.registerTabBackToHome(host)
        }
        com.harsh.shah.saavnmp3.utils.TvFocusHelper.applyTvOverscanIfNeeded(binding!!.getRoot())
        if (com.harsh.shah.saavnmp3.utils.TvFocusHelper.isTvDevice(requireContext())) {
            com.harsh.shah.saavnmp3.utils.TvFocusHelper.requestInitialFocus(binding!!.getRoot())
        }
        binding!!.toolbar.setNavigationOnClickListener { if (activity !is MainActivity) activity?.finish() }
        setupSettingsBentoAndSearch()
        val settingsSharedPrefManager = SettingsActivity.SettingsSharedPrefManager(requireContext())
        val sharedPreferenceManager: SharedPreferenceManager =
            SharedPreferenceManager.getInstance(requireContext())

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

        // Now Playing Studio appearance & ListenBrainz Scrobbling
        setupAppearanceAndScrobblerSettings()

        // Server & API failover
        binding!!.autoServerFailover?.setChecked(ServerConfig.isAutoFailoverEnabled(requireContext()))
        binding!!.autoServerFailover?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                ServerConfig.setAutoFailoverEnabled(requireContext(), isChecked)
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
        binding!!.themeChipGroup.setOnCheckedChangeListener { _: RadioGroup?, checkedId: Int ->
            val newTheme = if (checkedId == R.id.dark) "dark" else if (checkedId == R.id.light) "light" else "system"
            if (settingsSharedPrefManager.theme != newTheme) {
                settingsSharedPrefManager.theme = newTheme
                ThemeManager.setThemeMode(requireContext(), newTheme)
                BaseApplicationClass.updateTheme()
            }
        }

        binding?.dynamicColorSwitch?.visibility = View.GONE
        binding?.paletteSection?.visibility = View.GONE
        binding?.amoledSwitch?.visibility = View.GONE

        binding!!.downloadsSetting.setOnClickListener {
            startActivity(Intent(requireContext(), DownloadManagerActivity::class.java))
        }
        binding!!.statsWrappedSetting?.setOnClickListener {
            startActivity(Intent(requireContext(), ListeningStatsActivity::class.java))
        }
        binding!!.autoBackupSwitch?.setChecked(AutoBackupManager.isAutoBackupEnabled(requireContext()))
        binding!!.autoBackupSwitch?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                AutoBackupManager.setAutoBackupEnabled(requireContext(), isChecked)
            }
        })
        binding!!.fullBackupSetting?.setOnClickListener {
            showFullBackupOptionsDialog()
        }
        binding!!.autoUpdateSwitch?.setChecked(UpdateUtil.isAutoCheckEnabled(requireContext()))
        binding!!.autoUpdateSwitch?.setOnCheckChangeListener(object : OnCheckChangeListener {
            override fun onCheckChanged(isChecked: Boolean) {
                UpdateUtil.setAutoCheckEnabled(requireContext(), isChecked)
            }
        })
        binding!!.checkUpdatesSetting?.setOnClickListener {
            UpdateUtil.checkForUpdates(requireActivity(), showToasts = true)
        }
        binding!!.playbackDiagnosticsSetting?.setOnClickListener {
            showDiagnosticsDialog()
        }
        binding!!.aboutMelotuneSetting.setOnClickListener {
            startActivity(Intent(requireContext(), AboutActivity::class.java))
        }
        updateBackupAndStorageSummaries()
        try {
            val versionName = requireContext().packageManager.getPackageInfo(requireContext().packageName, 0).versionName
            binding!!.appVersionText.text = "Version $versionName"
        } catch (_: Exception) {
            binding!!.appVersionText.text = "Version info"
        }

        // Clear Cache with MaterialAlertDialogBuilder
        binding!!.clearCache.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Clear Cache")
                .setMessage("Are you sure you want to clear all cached data? Your saved playlists and liked songs will be preserved.")
                .setPositiveButton("Yes") { _: DialogInterface?, _: Int ->
                    sharedPreferenceManager.clearCacheAsync(requireContext()) {
                        updateBackupAndStorageSummaries()
                        Toast.makeText(requireContext(), "Cache cleared successfully", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("No", null)
                .show()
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
        val bottomSheet = BottomSheetDialog(requireContext(), R.style.MyBottomSheetDialogTheme)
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
            Toast.makeText(requireContext(), "Sleep timer turned off", Toast.LENGTH_SHORT).show()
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

        MaterialAlertDialogBuilder(requireContext())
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
        EqualizerSheetHelper.show(requireActivity() as androidx.appcompat.app.AppCompatActivity) { onTextReady ->
            pendingAutoEqCallback = onTextReady
            runCatching {
                autoEqFileLauncher.launch("text/*")
            }.onFailure {
                pendingAutoEqCallback = null
                Toast.makeText(requireContext(), "File picker unavailable; use Paste AutoEQ text", Toast.LENGTH_SHORT).show()
            }
        }
        updateAudioDspSummaries()
    }

    private fun updateBackupAndStorageSummaries() {
        val lastMs = AutoBackupManager.getLastBackupTimestampMs(requireContext())
        binding?.backupStatusText?.text = if (lastMs > 0L) {
            val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastMs))
            "Last auto-backup: $fmt · Tap to export or restore"
        } else {
            "Export or restore playlists, stats, EQ & settings"
        }

        Thread {
            val cacheBytes = dirSizeBytes(requireContext().cacheDir)
            val audioCacheMb = cacheBytes / (1024.0 * 1024.0)
            activity?.runOnUiThread {
                if (isAdded && activity?.isFinishing != true) {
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
        val options = arrayOf(
            "Export Full Backup (JSON)",
            "Restore Full Backup (JSON)",
            "Create Rolling Auto-Backup Now"
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Backup & Restore")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> fullBackupExportLauncher.launch("melotune_full_backup.json")
                    1 -> fullBackupImportLauncher.launch(arrayOf("application/json", "*/*"))
                    2 -> {
                        val file = AutoBackupManager.runAutoBackupIfDue(requireContext(), force = true)
                        updateBackupAndStorageSummaries()
                        Toast.makeText(
                            requireContext(),
                            if (file != null) "Snapshot saved: ${file.name}" else "Auto-backup failed",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showDiagnosticsDialog() {
        val report = PlaybackLogCollector.buildDiagnosticsReport(requireContext())
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Playback Diagnostics")
            .setMessage(report)
            .setPositiveButton("Copy Report") { _, _ ->
                val cm = requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Melotune Diagnostics", report))
                Toast.makeText(requireContext(), "Diagnostics copied to clipboard", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(requireContext(), "Diagnostics cleared", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun updateServerSettingsSummary() {
        val primary = ServerConfig.getPrimaryBaseUrl(requireContext())
        val backup = ServerConfig.getBackupBaseUrl(requireContext())
        val auto = ServerConfig.isAutoFailoverEnabled(requireContext())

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
        dialogBinding.primaryUrlInput.setText(ServerConfig.getPrimaryBaseUrl(requireContext()))
        dialogBinding.backupUrlInput.setText(ServerConfig.getBackupBaseUrl(requireContext()) ?: "")
        dialogBinding.autoFailoverSwitch.isChecked = ServerConfig.isAutoFailoverEnabled(requireContext())

        val dialog = MaterialAlertDialogBuilder(requireContext())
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
                ContextCompat.getColor(requireContext(), colorRes)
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

            ApiManager(requireContext()).testServer(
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
                        requireContext(),
                        dialogBinding.primaryUrlInput.text?.toString().orEmpty()
                    )
                    ServerConfig.setBackupBaseUrl(requireContext(), backup)
                    ServerConfig.setAutoFailoverEnabled(
                        requireContext(),
                        dialogBinding.autoFailoverSwitch.isChecked
                    )
                    updateServerSettingsSummary()
                    Toast.makeText(requireContext(), "Server settings saved", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
        }

        dialog.show()
    }

    fun onNewIntent(intent: android.content.Intent) {
        
        com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(requireActivity() as androidx.appcompat.app.AppCompatActivity)
    }

    override fun onResume() {
        super.onResume()
        if (activity !is MainActivity) {
            val host = activity as? androidx.appcompat.app.AppCompatActivity ?: return
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.syncSelection(
                host,
                com.harsh.shah.saavnmp3.utils.BottomNavHelper.Tab.SETTINGS
            )
            com.harsh.shah.saavnmp3.utils.BottomNavHelper.hideBackButtonIfBottomTab(host)
            MiniPlayerHelper.onActivityResume(host)
        }
        updateSleepTimerText()
        updateServerSettingsSummary()
        updateAppearanceAndScrobblerSummaries()
    }

    private fun setupAppearanceAndScrobblerSettings() {
        updateAppearanceAndScrobblerSummaries()
        binding?.playerAppearanceSetting?.visibility = View.GONE
        binding?.discordRpcSetting?.visibility = View.GONE
    }

    private fun updateAppearanceAndScrobblerSummaries() {}

    private fun setupSettingsBentoAndSearch() {
        val grid = binding?.root?.findViewById<android.widget.GridLayout>(R.id.settings_bento_grid)
        if (grid != null && grid.childCount == 0) {
            val cards = listOf(
                Triple("Audio Lab", R.drawable.ic_equalizer) {
                    EqualizerSheetHelper.show(requireActivity() as androidx.appcompat.app.AppCompatActivity) {
                        updateAudioDspSummaries()
                    }
                },
                Triple("Downloads", R.drawable.baseline_download_for_offline_24) {
                    startActivity(Intent(requireContext(), DownloadManagerActivity::class.java))
                },
                Triple("Stats & Wrapped", R.drawable.bolt_24px) {
                    startActivity(Intent(requireContext(), ListeningStatsActivity::class.java))
                },
                Triple("API Server", R.drawable.website) {
                    binding?.serverSettings?.performClick()
                }
            )
            val density = requireContext().resources.displayMetrics.density
            val margin = (4 * density).toInt()
            val pad = (14 * density).toInt()
            for ((index, item) in cards.withIndex()) {
                val (label, iconRes, onClick) = item
                val card = com.google.android.material.card.MaterialCardView(requireContext()).apply {
                    radius = 18 * density
                    cardElevation = 0f
                    strokeWidth = 0
                    setCardBackgroundColor(
                        com.google.android.material.color.MaterialColors.getColor(
                            this,
                            com.google.android.material.R.attr.colorSurfaceContainerLow
                        )
                    )
                    isClickable = true
                    isFocusable = true
                    layoutParams = android.widget.GridLayout.LayoutParams().apply {
                        width = 0
                        height = (82 * density).toInt()
                        columnSpec = android.widget.GridLayout.spec(index % 2, 1f)
                        rowSpec = android.widget.GridLayout.spec(index / 2)
                        setMargins(margin, margin, margin, margin)
                    }
                }
                val inner = android.widget.LinearLayout(requireContext()).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(pad, pad / 2, pad, pad / 2)
                }
                val icon = android.widget.ImageView(requireContext()).apply {
                    setImageResource(iconRes)
                    imageTintList = android.content.res.ColorStateList.valueOf(
                        ThemeManager.getPrimaryColor(requireContext())
                    )
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        (22 * density).toInt(),
                        (22 * density).toInt()
                    )
                }
                val tv = android.widget.TextView(requireContext()).apply {
                    text = label
                    setTextColor(
                        com.google.android.material.color.MaterialColors.getColor(
                            this,
                            com.google.android.material.R.attr.colorOnSurface
                        )
                    )
                    textSize = 14f
                    typeface = androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.avenir_next_bold)
                    setPadding(0, (8 * density).toInt(), 0, 0)
                }
                inner.addView(icon)
                inner.addView(tv)
                card.addView(inner)
                card.setOnClickListener { onClick() }
                grid.addView(card)
            }
        }

        val searchInput = binding?.root?.findViewById<android.widget.EditText>(R.id.settings_search_input)
        searchInput?.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val query = s?.toString()?.trim()?.lowercase().orEmpty()
                val container = binding?.root?.findViewById<android.view.ViewGroup>(R.id.settings_content_container)
                    ?: return
                grid?.visibility = if (query.isEmpty()) View.VISIBLE else View.GONE
                for (i in 0 until container.childCount) {
                    val child = container.getChildAt(i)
                    if (child.id == R.id.settings_bento_grid) continue
                    if (query.isEmpty()) {
                        child.visibility = View.VISIBLE
                    } else if (child is com.google.android.material.card.MaterialCardView) {
                        val hasMatch = viewContainsText(child, query)
                        child.visibility = if (hasMatch) View.VISIBLE else View.GONE
                    } else if (child is android.widget.TextView) {
                        child.visibility = View.GONE
                    }
                }
            }
        })
    }

    private fun viewContainsText(view: View, query: String): Boolean {
        if (view is android.widget.TextView) {
            if (view.text?.toString()?.lowercase()?.contains(query) == true) return true
        } else if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                if (viewContainsText(view.getChildAt(i), query)) return true
            }
        }
        return false
    }

    override fun onPause() {
        super.onPause()
        if (activity !is MainActivity) MiniPlayerHelper.onActivityPause(requireActivity() as androidx.appcompat.app.AppCompatActivity)
    }

    fun backPress(view: View?) {
        if (activity !is MainActivity) activity?.finish()
    }

    private fun View.setNavigationOnClickListener(listener: View.OnClickListener) {
        (this as? com.google.android.material.appbar.MaterialToolbar)?.setNavigationOnClickListener(listener)
    }

}
