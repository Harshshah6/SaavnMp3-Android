package com.harsh.shah.saavnmp3.utils

import android.content.Intent
import android.content.res.ColorStateList
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.audio.DspEqualizerAudioProcessor
import com.harsh.shah.saavnmp3.databinding.BottomSheetEqualizerBinding
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive 10-band DSP Equalizer BottomSheet controller used from both Now Playing and Settings.
 */
@UnstableApi
object EqualizerSheetHelper {

    private const val PROGRESS_ZERO_DB = 120 // Maps 0..240 -> -12.0..+12.0 dB in 0.1 dB steps

    fun show(
        activity: AppCompatActivity,
        onPickAutoEqFile: (((String) -> Unit) -> Unit)? = null
    ) {
        val sheetBinding = BottomSheetEqualizerBinding.inflate(LayoutInflater.from(activity))
        if (com.harsh.shah.saavnmp3.cast.CastManager.isCasting()) {
            Toast.makeText(
                activity,
                "Equalizer applies to phone playback only (casting active)",
                Toast.LENGTH_LONG
            ).show()
        }
        val tvDialog = TvFocusHelper.showCenteredDialogOrNull(activity, sheetBinding.root)
        val bottomSheetDialog = if (tvDialog == null) {
            BottomSheetDialog(activity, R.style.MyBottomSheetDialogTheme).apply {
                setContentView(sheetBinding.root)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        } else {
            null
        }
        val dismissSheet = {
            tvDialog?.dismiss()
            bottomSheetDialog?.dismiss()
        }

        val gains = MusicPlayerManager.dspBandGainsDb.copyOf()
        var preamp = MusicPlayerManager.dspPreampDb
        var bassStrength = MusicPlayerManager.dspBassStrength
        var dspOn = MusicPlayerManager.dspEnabled && MusicPlayerManager.eqPresetIndex < 0

        val greenColor = ContextCompat.getColor(activity, R.color.green)
        val textMain = ContextCompat.getColor(activity, R.color.textMain)
        val textSec = ContextCompat.getColor(activity, R.color.textSec)
        val tintList = ColorStateList.valueOf(greenColor)

        val bandSeekBars = ArrayList<SeekBar>(DspEqualizerAudioProcessor.BAND_COUNT)
        val bandValueLabels = ArrayList<TextView>(DspEqualizerAudioProcessor.BAND_COUNT)
        var updatingUi = false

        fun pushLive(presetId: Int) {
            MusicPlayerManager.setDspCustomParameters(
                enabled = dspOn,
                bandGainsDb = gains,
                preampDb = preamp,
                bassStrength = bassStrength,
                presetId = presetId
            )
            sheetBinding.eqStatusSubtitle.text = if (dspOn) {
                "Active · Works in background & Bluetooth"
            } else {
                "Bypassed (Flat) · Audio untouched"
            }
            sheetBinding.eqCurveView.setBandGainsDb(gains, dspOn)
        }

        fun refreshSlidersFromState() {
            updatingUi = true
            sheetBinding.eqMasterSwitch.isChecked = dspOn
            sheetBinding.eqPreampSeekbar.progress = dbToProgress(preamp)
            sheetBinding.eqPreampValue.text = formatDb(preamp)
            val bassPct = (bassStrength * 100f).roundToInt().coerceIn(0, 100)
            sheetBinding.eqBassSeekbar.progress = bassPct
            sheetBinding.eqBassValue.text = "$bassPct%"

            for (i in 0 until DspEqualizerAudioProcessor.BAND_COUNT) {
                val g = gains.getOrElse(i) { 0f }
                bandSeekBars.getOrNull(i)?.progress = dbToProgress(g)
                bandValueLabels.getOrNull(i)?.text = formatDb(g)
            }
            sheetBinding.eqCurveView.setBandGainsDb(gains, dspOn)
            updatingUi = false
        }

        // Build 10 frequency slider rows cleanly without per-band boilerplate
        val rowTopPad = (6 * activity.resources.displayMetrics.density).roundToInt()
        for (idx in 0 until DspEqualizerAudioProcessor.BAND_COUNT) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, if (idx == 0) 0 else rowTopPad, 0, rowTopPad)
            }
            val freqLabel = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    (52 * activity.resources.displayMetrics.density).roundToInt(),
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                text = "${DspEqualizerAudioProcessor.BAND_LABELS[idx]} Hz"
                setTextColor(textMain)
                textSize = 12f
            }
            val slider = SeekBar(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
                max = PROGRESS_ZERO_DB * 2
                progressTintList = tintList
                thumbTintList = tintList
                isFocusable = true
            }
            val dbLabel = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    (62 * activity.resources.displayMetrics.density).roundToInt(),
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                gravity = Gravity.END
                setTextColor(textSec)
                textSize = 12f
            }

            slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val newDb = progressToDb(progress)
                    dbLabel.text = formatDb(newDb)
                    if (!fromUser || updatingUi) return
                    gains[idx] = newDb
                    dspOn = true
                    sheetBinding.eqMasterSwitch.isChecked = true
                    sheetBinding.eqPresetChipGroup.clearCheck()
                    pushLive(MusicPlayerManager.PRESET_CUSTOM)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })

            row.addView(freqLabel)
            row.addView(slider)
            row.addView(dbLabel)
            sheetBinding.eqBandsContainer.addView(row)
            bandSeekBars.add(slider)
            bandValueLabels.add(dbLabel)
        }

        // Populate built-in presets + optional "Custom / AutoEQ" chip
        DspEqualizerAudioProcessor.Presets.ALL.forEach { preset ->
            val chip = Chip(activity).apply {
                text = preset.name
                isCheckable = true
                isFocusable = true
                chipStrokeWidth = 0f
                shapeAppearanceModel = shapeAppearanceModel.toBuilder()
                    .setAllCornerSizes(999f)
                    .build()
                setChipBackgroundColorResource(R.color.surfaceContainerHigh)
                tag = preset.id
                if (preset.id == MusicPlayerManager.eqPresetIndex) {
                    isChecked = true
                }
                setOnClickListener {
                    MusicPlayerManager.setEqualizerPreset(preset.id)
                    System.arraycopy(MusicPlayerManager.dspBandGainsDb, 0, gains, 0, gains.size)
                    preamp = MusicPlayerManager.dspPreampDb
                    bassStrength = MusicPlayerManager.dspBassStrength
                    dspOn = (preset.id != MusicPlayerManager.PRESET_OFF)
                    refreshSlidersFromState()
                    pushLive(preset.id)
                }
            }
            sheetBinding.eqPresetChipGroup.addView(chip)
        }

        sheetBinding.eqMasterSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (updatingUi) return@setOnCheckedChangeListener
            dspOn = isChecked
            pushLive(if (isChecked) MusicPlayerManager.PRESET_CUSTOM else MusicPlayerManager.PRESET_OFF)
        }

        sheetBinding.eqPreampSeekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                preamp = progressToDb(progress)
                sheetBinding.eqPreampValue.text = formatDb(preamp)
                if (!fromUser || updatingUi) return
                dspOn = true
                sheetBinding.eqMasterSwitch.isChecked = true
                pushLive(MusicPlayerManager.PRESET_CUSTOM)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        sheetBinding.eqBassSeekbar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                bassStrength = (progress / 100f).coerceIn(0f, 1f)
                sheetBinding.eqBassValue.text = "$progress%"
                if (!fromUser || updatingUi) return
                dspOn = true
                sheetBinding.eqMasterSwitch.isChecked = true
                pushLive(MusicPlayerManager.PRESET_CUSTOM)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        sheetBinding.eqResetBtn.setOnClickListener {
            MusicPlayerManager.setEqualizerPreset(MusicPlayerManager.PRESET_OFF)
            gains.fill(0f)
            preamp = 0f
            bassStrength = 0f
            dspOn = false
            refreshSlidersFromState()
            sheetBinding.eqPresetChipGroup.clearCheck()
            Toast.makeText(activity, "Equalizer reset to flat", Toast.LENGTH_SHORT).show()
        }

        sheetBinding.eqImportAutoeqBtn.setOnClickListener {
            val applyProfileText: (String) -> Unit = { rawText ->
                val profile = MusicPlayerManager.importAutoEqText(rawText)
                if (profile != null) {
                    System.arraycopy(MusicPlayerManager.dspBandGainsDb, 0, gains, 0, gains.size)
                    preamp = MusicPlayerManager.dspPreampDb
                    dspOn = true
                    sheetBinding.eqPresetChipGroup.clearCheck()
                    refreshSlidersFromState()
                    Toast.makeText(
                        activity,
                        "Imported ${profile.sourceFormat} AutoEQ profile",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        activity,
                        "Could not recognize GraphicEQ or Parametric Filter lines",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            if (onPickAutoEqFile != null) {
                val choices = arrayOf("Choose AutoEQ .txt file", "Paste AutoEQ text")
                MaterialAlertDialogBuilder(activity)
                    .setTitle("Import AutoEQ Profile")
                    .setItems(choices) { _, which ->
                        if (which == 0) {
                            onPickAutoEqFile(applyProfileText)
                        } else {
                            showPasteAutoEqDialog(activity, applyProfileText)
                        }
                    }
                    .show()
            } else {
                showPasteAutoEqDialog(activity, applyProfileText)
            }
        }

        sheetBinding.eqSystemEqBtn.setOnClickListener {
            dismissSheet()
            val sessionId = MusicPlayerManager.player?.audioSessionId ?: 0
            try {
                val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, activity.packageName)
                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                }
                activity.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(activity, "System Equalizer unavailable on this device", Toast.LENGTH_SHORT).show()
            }
        }

        refreshSlidersFromState()
        pushLive(MusicPlayerManager.eqPresetIndex)

        if (tvDialog != null) {
            tvDialog.show()
        } else {
            bottomSheetDialog?.show()
        }
    }

    fun readTextFromUri(activity: AppCompatActivity, uri: Uri): String? {
        return runCatching {
            activity.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
    }

    private fun showPasteAutoEqDialog(
        activity: AppCompatActivity,
        onTextSubmit: (String) -> Unit
    ) {
        val input = EditText(activity).apply {
            hint = "Preamp: -4.2 dB\nFilter 1: ON PK Fc 105 Hz Gain -3.1 dB Q 0.70\n\nor\n\nGraphicEQ: 25 -4.2; 40 -3.1; ..."
            minLines = 4
            maxLines = 8
            setPadding(40, 24, 40, 24)
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle("Paste AutoEQ Preset")
            .setView(input)
            .setPositiveButton("Apply") { _, _ ->
                onTextSubmit(input.text?.toString().orEmpty())
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun dbToProgress(db: Float): Int {
        return ((db - DspEqualizerAudioProcessor.MIN_GAIN_DB) * 10f).roundToInt()
            .coerceIn(0, PROGRESS_ZERO_DB * 2)
    }

    private fun progressToDb(progress: Int): Float {
        return ((progress - PROGRESS_ZERO_DB) / 10f).coerceIn(
            DspEqualizerAudioProcessor.MIN_GAIN_DB,
            DspEqualizerAudioProcessor.MAX_GAIN_DB
        )
    }

    private fun formatDb(db: Float): String {
        val prefix = if (db > 0.05f) "+" else ""
        return String.format(Locale.US, "%s%.1f dB", prefix, db)
    }
}
