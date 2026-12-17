package com.auranfc

import android.app.Application
import com.auranfc.core.AuraController
import com.auranfc.core.AuraNotifications

class AuraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AuraNotifications.ensureChannel(this)
        AuraController.reconcile(this)
    }
}
