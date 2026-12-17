package com.harsh.shah.saavnmp3.network

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.core.net.toUri

/**
 * Stores the user's preferred API server and builds the ordered list of servers
 * that should be tried for every request.
 *
 * The app ships with a primary server and can fall back to it when a user
 * points the app at a custom deployment (or a second backup instance) that
 * stops responding. Users manage this from Settings.
 */
object ServerConfig {
    private const val PREFS_NAME = "server_config"
    private const val KEY_PRIMARY_URL = "primary_url"
    private const val KEY_BACKUP_URL = "backup_url"
    private const val KEY_AUTO_FAILOVER = "auto_failover"
    private const val KEY_REVISION = "revision"

    const val DEFAULT_BASE_URL = "https://melotune.harshbits.com/api/"
    const val DEFAULT_BACKUP_BASE_URL = "https://melotune-1.harshbits.com/api/"

    /**
     * Unhealthy servers are moved to the back of the list for a short while so
     * a dead endpoint does not add a timeout to every request. Once the
     * cooldown expires it is retried first again, so a recovered primary is
     * picked up automatically.
     */
    private const val FAILURE_COOLDOWN_MS = 60_000L

    private val failedUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun prefs(context: Context?): SharedPreferences? =
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Returns a usable base URL, always ending with a slash.
     *
     * - Missing scheme gets https://
     * - A bare host (no path) gets /api/ appended
     * - Existing paths keep their path and just get a trailing slash
     */
    fun normalizeBaseUrl(raw: String?): String {
        var url = raw?.trim().orEmpty()
        if (url.isEmpty()) return DEFAULT_BASE_URL

        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            url = "https://$url"
        }

        val uri = url.toUri()
        val host = uri.host
        if (host.isNullOrBlank()) return DEFAULT_BASE_URL

        // IPv6 hosts come back from Uri without brackets.
        val hostPart = if (host.contains(":")) "[$host]" else host
        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        val scheme = uri.scheme?.lowercase() ?: "https"

        var path = uri.path.orEmpty()
        if (path.isBlank() || path == "/") path = "/api/"
        if (!path.endsWith("/")) path += "/"

        return "$scheme://$hostPart$portPart$path"
    }

    /**
     * Validates a server URL as typed by the user.
     * @return an error message, or null when the URL is usable.
     */
    fun validateBaseUrl(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return "Server URL cannot be empty"

        val withScheme = if (value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true)
        ) value else "https://$value"

        val uri = withScheme.toUri()
        if (uri.scheme?.lowercase() != "https") {
            return "Use an https:// URL"
        }
        if (uri.host.isNullOrBlank()) {
            return "Enter a valid host, for example https://melotune.harshbits.com/api/"
        }
        return null
    }

    fun isValidBaseUrl(raw: String?): Boolean = validateBaseUrl(raw) == null

    fun getPrimaryBaseUrl(context: Context?): String {
        val stored = prefs(context)?.getString(KEY_PRIMARY_URL, null)
        return if (stored.isNullOrBlank()) DEFAULT_BASE_URL else normalizeBaseUrl(stored)
    }

    fun getBackupBaseUrl(context: Context?): String? {
        val sp = prefs(context)
        if (sp == null || !sp.contains(KEY_BACKUP_URL)) {
            return DEFAULT_BACKUP_BASE_URL
        }
        val stored = sp.getString(KEY_BACKUP_URL, null)
        return if (stored.isNullOrBlank()) null else normalizeBaseUrl(stored)
    }

    fun isAutoFailoverEnabled(context: Context?): Boolean =
        prefs(context)?.getBoolean(KEY_AUTO_FAILOVER, true) ?: true

    /**
     * Ordered list of base URLs to try. When failover is disabled only the
     * primary URL is returned.
     */
    fun getBaseUrls(context: Context?): List<String> {
        val primary = getPrimaryBaseUrl(context)
        val urls = mutableListOf(primary)

        if (isAutoFailoverEnabled(context)) {
            getBackupBaseUrl(context)?.let {
                if (it != primary) urls.add(it)
            }
            // The app's own server is the last resort when a custom primary
            // (or backup) stops responding.
            if (DEFAULT_BASE_URL != primary && DEFAULT_BASE_URL !in urls) {
                urls.add(DEFAULT_BASE_URL)
            }
        }

        val now = System.currentTimeMillis()
        return urls.sortedBy { baseUrl ->
            val until = failedUntil[baseUrl] ?: 0L
            if (until > now) 1 else 0
        }
    }

    fun setPrimaryBaseUrl(context: Context?, url: String) {
        val normalized = normalizeBaseUrl(url)
        prefs(context)?.edit { putString(KEY_PRIMARY_URL, normalized) }
        bumpRevision(context)
        clearFailures()
    }

    fun setBackupBaseUrl(context: Context?, url: String?) {
        val normalized = url?.trim().orEmpty()
        prefs(context)?.edit {
            if (url == null) remove(KEY_BACKUP_URL)
            else if (normalized.isEmpty()) putString(KEY_BACKUP_URL, "")
            else putString(KEY_BACKUP_URL, normalizeBaseUrl(normalized))
        }
        bumpRevision(context)
        clearFailures()
    }

    fun setAutoFailoverEnabled(context: Context?, enabled: Boolean) {
        prefs(context)?.edit { putBoolean(KEY_AUTO_FAILOVER, enabled) }
        bumpRevision(context)
        clearFailures()
    }

    fun resetToDefaults(context: Context?) {
        prefs(context)?.edit {
            remove(KEY_PRIMARY_URL)
            remove(KEY_BACKUP_URL)
            putBoolean(KEY_AUTO_FAILOVER, true)
        }
        bumpRevision(context)
        clearFailures()
    }

    /**
     * Monotonically increasing value that changes whenever server settings are
     * saved. Screens can compare it to know when to reload their data.
     */
    fun revision(context: Context?): Int = prefs(context)?.getInt(KEY_REVISION, 0) ?: 0

    private fun bumpRevision(context: Context?) {
        val prefs = prefs(context) ?: return
        prefs.edit { putInt(KEY_REVISION, prefs.getInt(KEY_REVISION, 0) + 1) }
    }

    /**
     * Marks a server as temporarily unhealthy after a connection-level failure.
     */
    fun markBaseUrlFailure(url: String) {
        failedUntil[normalizeBaseUrl(url)] = System.currentTimeMillis() + FAILURE_COOLDOWN_MS
    }

    /**
     * Clears any remembered failure for a server that answered successfully.
     */
    fun markBaseUrlSuccess(url: String) {
        failedUntil.remove(normalizeBaseUrl(url))
    }

    private fun clearFailures() {
        failedUntil.clear()
    }

    fun isUsingDefaultServer(context: Context?): Boolean {
        val stored = prefs(context)?.getString(KEY_PRIMARY_URL, null)
        return stored.isNullOrBlank() || normalizeBaseUrl(stored) == DEFAULT_BASE_URL
    }
}
