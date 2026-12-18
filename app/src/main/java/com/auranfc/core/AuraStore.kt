package com.auranfc.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Activation durations offered by the slider, in seconds. 0 means "until turned off". */
val DURATION_STEPS = listOf(10, 20, 30, 45, 60, 120, 300, 0)
const val DEFAULT_DURATION_SECONDS = 30

data class AuraState(
    val url: String,
    val active: Boolean,
    /** Epoch millis when emulation stops, or 0 for indefinite. */
    val expiresAt: Long,
    /** Epoch millis when the tag was last turned on, or 0 if unknown. (expiresAt - activatedAt) is the total length. */
    val activatedAt: Long,
    val durationSeconds: Int,
    val keepAuraVisible: Boolean,
    val showAura: Boolean,
    val lastReadAt: Long,
    /** Whether other apps may change the link through the intent API. Off by default. */
    val allowExternalUrl: Boolean,
    val overlaySkipped: Boolean,
    val notificationsSkipped: Boolean,
) {
    /** Active and not past its expiry. This is what the HCE service trusts. */
    fun isLive(now: Long = System.currentTimeMillis()) =
        active && url.isNotEmpty() && (expiresAt == 0L || now < expiresAt)
}

/**
 * Persistent configuration and activation state, backed by SharedPreferences so the
 * HCE service can read it synchronously on the binder thread even after process death.
 */
class AuraStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("aura", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<AuraState> = _state.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _state.value = read()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun current(): AuraState = read()

    private fun read() = AuraState(
        url = prefs.getString(KEY_URL, "") ?: "",
        active = prefs.getBoolean(KEY_ACTIVE, false),
        expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L),
        activatedAt = prefs.getLong(KEY_ACTIVATED_AT, 0L),
        durationSeconds = prefs.getInt(KEY_DURATION, DEFAULT_DURATION_SECONDS)
            .takeIf { it in DURATION_STEPS } ?: DEFAULT_DURATION_SECONDS,
        keepAuraVisible = prefs.getBoolean(KEY_KEEP_AURA, true),
        showAura = prefs.getBoolean(KEY_SHOW_AURA, true),
        lastReadAt = prefs.getLong(KEY_LAST_READ, 0L),
        allowExternalUrl = prefs.getBoolean(KEY_ALLOW_EXTERNAL_URL, false),
        overlaySkipped = prefs.getBoolean(KEY_OVERLAY_SKIPPED, false),
        notificationsSkipped = prefs.getBoolean(KEY_NOTIFICATIONS_SKIPPED, false),
    )

    fun setUrl(url: String) = prefs.edit().putString(KEY_URL, url).apply()

    fun setActive(active: Boolean, expiresAt: Long, activatedAt: Long = 0L) =
        prefs.edit()
            .putBoolean(KEY_ACTIVE, active)
            .putLong(KEY_EXPIRES_AT, expiresAt)
            .putLong(KEY_ACTIVATED_AT, activatedAt)
            .commit()

    fun setDurationSeconds(seconds: Int) = prefs.edit().putInt(KEY_DURATION, seconds).apply()
    fun markRead(at: Long) = prefs.edit().putLong(KEY_LAST_READ, at).apply()
    fun setAllowExternalUrl(v: Boolean) = prefs.edit().putBoolean(KEY_ALLOW_EXTERNAL_URL, v).apply()
    fun skipOverlay() = prefs.edit().putBoolean(KEY_OVERLAY_SKIPPED, true).apply()
    fun skipNotifications() = prefs.edit().putBoolean(KEY_NOTIFICATIONS_SKIPPED, true).apply()

    /** True only the first time it is called, and only if the tile isn't already added. */
    fun consumeTileOffer(): Boolean {
        if (prefs.getBoolean(KEY_TILE_OFFERED, false) || prefs.getBoolean(KEY_TILE_ADDED, false)) return false
        prefs.edit().putBoolean(KEY_TILE_OFFERED, true).apply()
        return true
    }

    fun setTileAdded(added: Boolean) = prefs.edit().putBoolean(KEY_TILE_ADDED, added).apply()

    /** When the update check last succeeded, and the releases/latest response it got. */
    fun lastUpdateCheck(): Long = prefs.getLong(KEY_UPDATE_CHECKED_AT, 0L)
    fun latestReleaseJson(): String? = prefs.getString(KEY_UPDATE_JSON, null)
    fun setLatestRelease(json: String, checkedAt: Long) =
        prefs.edit().putString(KEY_UPDATE_JSON, json).putLong(KEY_UPDATE_CHECKED_AT, checkedAt).apply()

    companion object {
        private const val KEY_URL = "url"
        private const val KEY_ACTIVE = "active"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_ACTIVATED_AT = "activated_at"
        private const val KEY_DURATION = "duration_s"
        private const val KEY_KEEP_AURA = "keep_aura"
        private const val KEY_SHOW_AURA = "show_aura"
        private const val KEY_LAST_READ = "last_read"
        private const val KEY_ALLOW_EXTERNAL_URL = "allow_external_url"
        private const val KEY_OVERLAY_SKIPPED = "overlay_skipped"
        private const val KEY_NOTIFICATIONS_SKIPPED = "notifications_skipped"
        private const val KEY_UPDATE_CHECKED_AT = "update_checked_at"
        private const val KEY_UPDATE_JSON = "update_json"
        private const val KEY_TILE_OFFERED = "tile_offered"
        private const val KEY_TILE_ADDED = "tile_added"

        @Volatile private var instance: AuraStore? = null

        fun get(context: Context): AuraStore =
            instance ?: synchronized(this) {
                instance ?: AuraStore(context).also { instance = it }
            }
    }
}
