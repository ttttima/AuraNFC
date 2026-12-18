package com.auranfc.api

/**
 * Decides what to do with the "url" extra of an incoming command. The intent API is reachable by
 * any installed app, so changing the link from outside only works when the user switched
 * "Let other apps change the link" on.
 *
 * Pure Kotlin, so it is unit-tested on the JVM.
 */
object UrlPolicy {

    sealed interface Decision {
        /** Do not touch the saved link (the command, if any, still runs). */
        data object Ignore : Decision
        /** Save [url] as the new link first. */
        data class Apply(val url: String) : Decision
        /** Refuse the whole command. */
        data object Refuse : Decision
    }

    fun decide(action: String, url: String?, allowExternalUrl: Boolean): Decision {
        if (action != AuraApi.ACTION_ACTIVATE && action != AuraApi.ACTION_SET_URL) return Decision.Ignore
        if (!allowExternalUrl) {
            // ACTIVATE keeps working and just uses the saved link; SET_URL has no other purpose.
            return if (action == AuraApi.ACTION_SET_URL) Decision.Refuse else Decision.Ignore
        }
        return if (url == null) Decision.Ignore else Decision.Apply(url)
    }
}
