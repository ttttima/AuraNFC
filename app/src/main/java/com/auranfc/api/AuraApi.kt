package com.auranfc.api

import android.content.Intent
import android.os.Bundle

/**
 * Public Intent API for Tasker, MacroDroid, Bixby Routines, adb and other automation apps.
 *
 * Broadcast (target package `com.auranfc`) or start-activity, with actions:
 *  - [ACTION_ACTIVATE]   extras: [EXTRA_URL] (optional), [EXTRA_DURATION] seconds (optional, 0 = indefinite)
 *  - [ACTION_DEACTIVATE]
 *  - [ACTION_TOGGLE]     extras: [EXTRA_DURATION] (optional)
 *  - [ACTION_SET_URL]    extras: [EXTRA_URL]
 *
 * After every change AuraNFC broadcasts [ACTION_STATE_CHANGED] with [EXTRA_ACTIVE].
 */
object AuraApi {
    const val ACTION_ACTIVATE = "com.auranfc.action.ACTIVATE"
    const val ACTION_DEACTIVATE = "com.auranfc.action.DEACTIVATE"
    const val ACTION_TOGGLE = "com.auranfc.action.TOGGLE"
    const val ACTION_SET_URL = "com.auranfc.action.SET_URL"
    const val ACTION_STATE_CHANGED = "com.auranfc.action.STATE_CHANGED"

    const val EXTRA_URL = "url"
    const val EXTRA_DURATION = "duration"
    const val EXTRA_ACTIVE = "active"

    /** Internal actions: notification Stop button, expiry alarm, launcher shortcuts. */
    const val ACTION_INTERNAL_STOP = "com.auranfc.internal.STOP"
    const val ACTION_INTERNAL_EXPIRE = "com.auranfc.internal.EXPIRE"
    const val ACTION_SHORTCUT_ACTIVATE = "com.auranfc.internal.SHORTCUT_ACTIVATE"
    const val ACTION_SHORTCUT_DEACTIVATE = "com.auranfc.internal.SHORTCUT_DEACTIVATE"
    const val ACTION_SHORTCUT_TOGGLE = "com.auranfc.internal.SHORTCUT_TOGGLE"

    /** Separate launcher entry ("Aura Toggle") for Samsung side-key / RegiStar "open app". */
    const val TOGGLE_LAUNCHER_ALIAS = "com.auranfc.ToggleLauncher"

    /**
     * Reads the duration extra in seconds. Automation apps send numbers as Int, Long or String,
     * so all are accepted, plus "indefinite"/"inf"/"forever". Returns null when absent or invalid.
     */
    fun durationFrom(extras: Bundle?): Int? {
        @Suppress("DEPRECATION")
        val raw = extras?.get(EXTRA_DURATION) ?: return null
        return parseDuration(raw)
    }

    fun parseDuration(raw: Any): Int? = when (raw) {
        is Int -> raw.takeIf { it >= 0 }
        is Long -> raw.takeIf { it in 0..Int.MAX_VALUE }?.toInt()
        is String -> when (raw.trim().lowercase()) {
            "indefinite", "inf", "infinite", "forever", "∞" -> 0
            else -> raw.trim().removeSuffix("s").trim().toIntOrNull()?.takeIf { it >= 0 }
        }
        else -> null
    }

    fun stateChanged(active: Boolean): Intent =
        Intent(ACTION_STATE_CHANGED).putExtra(EXTRA_ACTIVE, active)
}
