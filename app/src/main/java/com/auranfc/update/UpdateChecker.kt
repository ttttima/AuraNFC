package com.auranfc.update

import android.content.Context
import com.auranfc.BuildConfig
import com.auranfc.core.AuraStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A newer release found on GitHub, with everything needed to download and verify it. */
data class Release(
    /** Version without the leading "v", e.g. "1.0.5". */
    val version: String,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
    val sumsUrl: String,
)

/**
 * Looks for a newer GitHub release every time the app comes to the foreground (with a short guard
 * against double checks). Every failure (no internet, rate limit, bad JSON) is silent and retried
 * next time.
 */
object UpdateChecker {

    private const val LATEST_URL = "https://api.github.com/repos/ttttima/AuraNFC/releases/latest"
    private const val SUMS_NAME = "SHA256SUMS.txt"
    /** Two foregrounds this close together cause only one request. */
    const val GUARD_MS = 60_000L
    private const val TIMEOUT_MS = 10_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var lastCheckAt = 0L

    private val _latest = MutableStateFlow<Release?>(null)
    /** The newer release to offer, or null when up to date or unknown. */
    val latest: StateFlow<Release?> = _latest.asStateFlow()

    private val _dismissed = MutableStateFlow(false)
    /** True after "Later", until the app comes to the foreground again. */
    val dismissed: StateFlow<Boolean> = _dismissed.asStateFlow()

    /** "Later": hide the offer until the next app open. */
    fun later() {
        _dismissed.value = true
    }

    /** True if a check should run now, given when the last one started (0 = never). */
    fun shouldCheck(now: Long, lastCheckAt: Long): Boolean =
        lastCheckAt == 0L || now < lastCheckAt || now - lastCheckAt >= GUARD_MS

    /** Call when MainActivity comes to the foreground. */
    fun onForeground(context: Context) {
        val app = context.applicationContext
        _dismissed.value = false
        val now = System.currentTimeMillis()
        if (!shouldCheck(now, lastCheckAt)) return
        lastCheckAt = now
        scope.launch {
            val store = AuraStore.get(app)
            // Offer what the last check found right away, even before (or without) a network answer.
            _latest.value = store.latestReleaseJson()?.let(::parse)?.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }

            val body = fetch() ?: return@launch
            store.setLatestRelease(body, now)
            _latest.value = parse(body)?.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }
        }
    }

    /** Returns the response body, or null on any failure. */
    private fun fetch(): String? = try {
        val connection = URL(LATEST_URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            connection.disconnect()
        }
    } catch (e: Exception) {
        null
    }

    /** Reads a releases/latest response. Returns null for anything unusable. */
    fun parse(json: String): Release? = try {
        val root = JSONObject(json)
        val assetArray = root.optJSONArray("assets")
        val assets = buildList {
            if (assetArray != null) {
                for (i in 0 until assetArray.length()) {
                    val a = assetArray.getJSONObject(i)
                    add(Asset(a.getString("name"), a.getString("browser_download_url"), a.optLong("size", 0L)))
                }
            }
        }
        pick(root.getString("tag_name"), root.optBoolean("draft", false), root.optBoolean("prerelease", false), assets)
    } catch (e: Exception) {
        null
    }

    data class Asset(val name: String, val url: String, val size: Long)

    /** Builds a [Release] from the parsed fields, or null for drafts, prereleases or missing assets. */
    fun pick(tagName: String, draft: Boolean, prerelease: Boolean, assets: List<Asset>): Release? {
        if (draft || prerelease) return null
        val apk = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) } ?: return null
        val sums = assets.firstOrNull { it.name == SUMS_NAME } ?: return null
        return Release(
            version = tagName.trim().removePrefix("v").removePrefix("V"),
            apkName = apk.name,
            apkUrl = apk.url,
            apkSize = apk.size,
            sumsUrl = sums.url,
        )
    }

    /** True if [latest] is a higher version than [current], comparing numeric parts (1.0.10 > 1.0.9). */
    fun isNewer(latest: String, current: String): Boolean {
        val a = versionParts(latest)
        val b = versionParts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** "v1.0.3-debug" becomes [1, 0, 3]. */
    private fun versionParts(version: String): List<Int> =
        version.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }

    /** Finds [apkName] in the text of a `sha256sum` file and returns its lowercase hash. */
    fun expectedHash(sums: String, apkName: String): String? =
        sums.lineSequence().firstNotNullOfOrNull { line ->
            val parts = line.trim().split(Regex("\\s+"), limit = 2)
            if (parts.size == 2 && parts[1].trimStart('*') == apkName) parts[0].lowercase() else null
        }
}
