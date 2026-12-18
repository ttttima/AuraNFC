package com.auranfc.assist

import android.service.voice.VoiceInteractionService

/**
 * Makes AuraNFC selectable as the "Digital assistant app". Holding the side key then shows an
 * [AuraSession], which toggles the tag and hides again without drawing anything.
 */
class AuraVoiceService : VoiceInteractionService()
