package com.harsh.shah.saavnmp3.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.widget.Toast
import androidx.core.net.toUri
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.databinding.BottomSheetUpdateAvailableBinding
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.network.utility.RequestNetworkController
import org.json.JSONObject
import java.util.Locale

/**
 * Checks GitHub Releases and displays an IzzyOnDroid-friendly Material 3 changelog sheet.
 * Hands off APK downloads to the system browser/downloader without requiring REQUEST_INSTALL_PACKAGES.
 */
object UpdateUtil {

    private const val PREF_NAME = "melotune_update_prefs"
    private const val KEY_AUTO_CHECK = "auto_check_updates"
    private const val KEY_SKIPPED_TAG = "skipped_release_tag"

    data class ReleaseInfo(
        val tagName: String,
        val releaseNotes: String,
        val htmlUrl: String,
        val apkDownloadUrl: String?,
        val apkSizeBytes: Long,
        val publishedDate: String
    )

    fun isAutoCheckEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_CHECK, true)
    }

    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_CHECK, enabled)
            .apply()
    }

    fun checkForUpdates(context: Context, showToasts: Boolean = false) {
        if (!showToasts && !isAutoCheckEnabled(context)) {
            return
        }

        val requestNetwork = RequestNetwork(context)
        requestNetwork.startRequestNetwork(
            RequestNetworkController.GET,
            "https://api.github.com/repos/Harshshah6/SaavnMp3-Android/releases/latest",
            "UPDATE_CHECK",
            object : RequestNetwork.RequestListener {
                override fun onResponse(
                    tag: String?,
                    response: String?,
                    responseHeaders: HashMap<String?, Any?>?
                ) {
                    try {
                        val release = parseReleaseJson(response.toString())
                        val appVersion = context.packageManager
                            .getPackageInfo(context.packageName, 0).versionName.orEmpty()

                        val latestVersionStr = release.tagName.replace("v", "", ignoreCase = true)
                        val currentVersionStr = appVersion.replace("v", "", ignoreCase = true)

                        if (isVersionGreater(latestVersionStr, currentVersionStr)) {
                            val skipped = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                                .getString(KEY_SKIPPED_TAG, "")
                            if (!showToasts && skipped == release.tagName) {
                                return
                            }
                            PlaybackLogCollector.log("Update", "Found new release ${release.tagName}")
                            showChangelogSheet(context, release, appVersion)
                        } else if (showToasts) {
                            Toast.makeText(
                                context,
                                "You are on the latest version ($appVersion)!",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("UpdateUtil", "Failed to parse update info", e)
                        PlaybackLogCollector.log("Update", "Parse error: ${e.message}")
                        if (showToasts) {
                            Toast.makeText(context, "Failed to check for updates.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    android.util.Log.e("UpdateUtil", "Update check failed: $message")
                    PlaybackLogCollector.log("Update", "Check failed: $message")
                    if (showToasts) {
                        Toast.makeText(context, "Failed to check for updates.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    internal fun parseReleaseJson(rawJson: String): ReleaseInfo {
        val obj = JSONObject(rawJson)
        val tagName = obj.optString("tag_name", "")
        val htmlUrl = obj.optString("html_url", "")
        val rawBody = obj.optString("body", "").trim()
            .ifBlank { "Bug fixes, performance enhancements, and stability improvements." }
        val published = obj.optString("published_at", "").take(10)

        var apkUrl: String? = null
        var apkSize = 0L
        val assets = obj.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val dl = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) && dl.isNotBlank()) {
                    apkUrl = dl
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
        }
        return ReleaseInfo(
            tagName = tagName,
            releaseNotes = formatReleaseNotes(rawBody),
            htmlUrl = htmlUrl,
            apkDownloadUrl = apkUrl,
            apkSizeBytes = apkSize,
            publishedDate = published
        )
    }

    private fun showChangelogSheet(
        context: Context,
        release: ReleaseInfo,
        currentVersion: String
    ) {
        val act = context as? Activity ?: return
        if (act.isFinishing || act.isDestroyed) return

        val binding = BottomSheetUpdateAvailableBinding.inflate(LayoutInflater.from(act))
        binding.updateTitleText.text = "Melotune ${release.tagName}"
        val sizeStr = if (release.apkSizeBytes > 0L) {
            String.format(Locale.US, " · %.1f MB APK", release.apkSizeBytes / (1024.0 * 1024.0))
        } else {
            ""
        }
        val dateStr = if (release.publishedDate.isNotBlank()) " · ${release.publishedDate}" else ""
        binding.updateMetaText.text = "Current: v${currentVersion.removePrefix("v")}$sizeStr$dateStr"
        binding.updateChangelogText.text = release.releaseNotes

        val tvDialog = TvFocusHelper.showCenteredDialogOrNull(act, binding.root)
        val sheet = if (tvDialog == null) {
            BottomSheetDialog(act, R.style.MyBottomSheetDialogTheme).apply {
                setContentView(binding.root)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        } else {
            null
        }
        val dismissSheet = {
            tvDialog?.dismiss()
            sheet?.dismiss()
        }

        binding.updateDownloadBtn.text = if (release.apkDownloadUrl != null) {
            "Download APK"
        } else {
            "Open GitHub Release"
        }

        binding.updateDownloadBtn.setOnClickListener {
            dismissSheet()
            val targetUrl = release.apkDownloadUrl
                ?: release.htmlUrl.withUtmParameters("update", "release_page")
            if (targetUrl.isNotBlank()) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, targetUrl.toUri()))
                }.onFailure {
                    Toast.makeText(context, "Unable to open download link", Toast.LENGTH_SHORT).show()
                }
            }
        }

        binding.updateSkipBtn.setOnClickListener {
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SKIPPED_TAG, release.tagName)
                .apply()
            dismissSheet()
            Toast.makeText(context, "Skipped ${release.tagName}", Toast.LENGTH_SHORT).show()
        }

        binding.updateLaterBtn.setOnClickListener {
            dismissSheet()
        }

        if (tvDialog != null) tvDialog.show() else sheet?.show()
    }

    internal fun formatReleaseNotes(rawBody: String): String {
        return rawBody.lines()
            .joinToString("\n") { line ->
                val cleaned = line.trim()
                    .replace("**", "")
                    .replace("`", "")
                when {
                    cleaned.startsWith("### ") -> "\n${cleaned.removePrefix("### ").uppercase(Locale.US)}"
                    cleaned.startsWith("## ") -> cleaned.removePrefix("## ")
                    cleaned.startsWith("- ") -> "• ${cleaned.removePrefix("- ")}"
                    cleaned.startsWith("* ") -> "• ${cleaned.removePrefix("* ")}"
                    else -> cleaned
                }
            }
            .trim()
    }

    @JvmName("isVersionGreater")
    internal fun isVersionGreater(latest: String, current: String): Boolean {
        val latestParts = latest.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val currentParts = current.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }

        val length = kotlin.math.max(latestParts.size, currentParts.size)
        for (i in 0 until length) {
            val l = latestParts.getOrNull(i) ?: 0
            val c = currentParts.getOrNull(i) ?: 0
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }
}
