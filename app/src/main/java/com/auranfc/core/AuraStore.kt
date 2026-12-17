package com.auranfc.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Activation durations offered in settings. 0 means "until turned off". */
enum class AuraDuration(val seconds: Int, val label: String) {
    S10(10, "10 s"),
    S30(30, "30 s"),
    S60(60, "60 s"),
    INDEFINITE(0, "∞");

    companion object {
        fun fromSeconds(s: Int) = entries.firstOrNull { it.seconds == s } ?: S30
    }
}

data class AuraState(
    val url: String,
    val active: Boolean,
    /** Epoch millis when emulation stops, or 0 for indefinite. */
    val expiresAt: Long,
    val duration: AuraDuration,
    val keepAuraVisible: Boolean,
    val showAura: Boolean,
    val externalControl: Boolean,
    val sideKeyLauncher: Boolean,
    val lastReadAt: Long,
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
        duration = AuraDuration.fromSeconds(prefs.getInt(KEY_DURATION, AuraDuration.S30.seconds)),
        keepAuraVisible = prefs.getBoolean(KEY_KEEP_AURA, false),
        showAura = prefs.getBoolean(KEY_SHOW_AURA, true),
        externalControl = prefs.getBoolean(KEY_EXTERNAL, true),
        sideKeyLauncher = prefs.getBoolean(KEY_SIDE_KEY, false),
        lastReadAt = prefs.getLong(KEY_LAST_READ, 0L),
    )

    fun setUrl(url: String) = prefs.edit().putString(KEY_URL, url).apply()

    fun setActive(active: Boolean, expiresAt: Long) =
        prefs.edit().putBoolean(KEY_ACTIVE, active).putLong(KEY_EXPIRES_AT, expiresAt).commit()

    fun setDuration(d: AuraDuration) = prefs.edit().putInt(KEY_DURATION, d.seconds).apply()
    fun setKeepAuraVisible(v: Boolean) = prefs.edit().putBoolean(KEY_KEEP_AURA, v).apply()
    fun setShowAura(v: Boolean) = prefs.edit().putBoolean(KEY_SHOW_AURA, v).apply()
    fun setExternalControl(v: Boolean) = prefs.edit().putBoolean(KEY_EXTERNAL, v).apply()
    fun setSideKeyLauncher(v: Boolean) = prefs.edit().putBoolean(KEY_SIDE_KEY, v).apply()
    fun markRead(at: Long) = prefs.edit().putLong(KEY_LAST_READ, at).apply()

    /** True only the first time it is called; used to ask for notification access once. */
    fun consumeFirstNotificationPrompt(): Boolean {
        if (prefs.getBoolean(KEY_NOTIF_ASKED, false)) return false
        prefs.edit().putBoolean(KEY_NOTIF_ASKED, true).apply()
        return true
    }

    companion object {
        private const val KEY_URL = "url"
        private const val KEY_ACTIVE = "active"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_DURATION = "duration_s"
        private const val KEY_KEEP_AURA = "keep_aura"
        private const val KEY_SHOW_AURA = "show_aura"
        private const val KEY_EXTERNAL = "external_control"
        private const val KEY_SIDE_KEY = "side_key_launcher"
        private const val KEY_LAST_READ = "last_read"
        private const val KEY_NOTIF_ASKED = "notif_asked"

        @Volatile private var instance: AuraStore? = null

        fun get(context: Context): AuraStore =
            instance ?: synchronized(this) {
                instance ?: AuraStore(context).also { instance = it }
            }
    }
}
