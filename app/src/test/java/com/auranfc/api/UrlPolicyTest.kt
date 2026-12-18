package com.auranfc.api

import com.auranfc.api.UrlPolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlPolicyTest {

    private val url = "https://example.com"

    @Test fun activateUrlIsIgnoredWhenSwitchIsOff() =
        assertEquals(Decision.Ignore, UrlPolicy.decide(AuraApi.ACTION_ACTIVATE, url, allowExternalUrl = false))

    @Test fun setUrlIsRefusedWhenSwitchIsOff() =
        assertEquals(Decision.Refuse, UrlPolicy.decide(AuraApi.ACTION_SET_URL, url, allowExternalUrl = false))

    @Test fun setUrlWithoutUrlIsStillRefusedWhenSwitchIsOff() =
        assertEquals(Decision.Refuse, UrlPolicy.decide(AuraApi.ACTION_SET_URL, null, allowExternalUrl = false))

    @Test fun activateUrlIsAppliedWhenSwitchIsOn() =
        assertEquals(Decision.Apply(url), UrlPolicy.decide(AuraApi.ACTION_ACTIVATE, url, allowExternalUrl = true))

    @Test fun setUrlIsAppliedWhenSwitchIsOn() =
        assertEquals(Decision.Apply(url), UrlPolicy.decide(AuraApi.ACTION_SET_URL, url, allowExternalUrl = true))

    @Test fun missingUrlIsIgnoredWhenSwitchIsOn() {
        assertEquals(Decision.Ignore, UrlPolicy.decide(AuraApi.ACTION_ACTIVATE, null, allowExternalUrl = true))
        assertEquals(Decision.Ignore, UrlPolicy.decide(AuraApi.ACTION_SET_URL, null, allowExternalUrl = true))
    }

    @Test fun activateWithoutUrlAlwaysWorks() {
        assertEquals(Decision.Ignore, UrlPolicy.decide(AuraApi.ACTION_ACTIVATE, null, allowExternalUrl = false))
    }

    @Test fun otherActionsNeverTouchTheUrl() {
        listOf(
            AuraApi.ACTION_TOGGLE,
            AuraApi.ACTION_DEACTIVATE,
            AuraApi.ACTION_SHORTCUT_ACTIVATE,
            AuraApi.ACTION_SHORTCUT_TOGGLE,
            AuraApi.ACTION_INTERNAL_STOP,
        ).forEach { action ->
            assertEquals(Decision.Ignore, UrlPolicy.decide(action, url, allowExternalUrl = true))
            assertEquals(Decision.Ignore, UrlPolicy.decide(action, url, allowExternalUrl = false))
        }
    }
}
