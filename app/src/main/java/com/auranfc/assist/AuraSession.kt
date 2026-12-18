package com.auranfc.assist

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import com.auranfc.api.AuraApi
import com.auranfc.api.AuraCommands
import com.auranfc.api.ToggleFeedback

/**
 * One side-key press-and-hold: toggle the tag, give feedback, and hide at once. The session has
 * no UI at all, so the app you were in stays visible and in front.
 */
class AuraSession(context: Context) : VoiceInteractionSession(context) {

    override fun onCreate() {
        super.onCreate()
        setUiEnabled(false)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        ToggleFeedback.give(context, AuraCommands.handle(context, Intent(AuraApi.ACTION_SHORTCUT_TOGGLE)))
        hide()
    }
}
