package com.auranfc.core

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.auranfc.MainActivity
import com.auranfc.R
import com.auranfc.api.AuraApi
import com.auranfc.api.AuraInternalReceiver

/** The quiet "NFC tag is on" notification with a countdown and a Stop action. */
object AuraNotifications {

    private const val CHANNEL_ID = "aura_active"
    private const val ID_ACTIVE = 1

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.channel_active), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.channel_active_desc)
                setShowBadge(false)
            },
        )
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun showActive(context: Context, state: AuraState) {
        if (!canPost(context)) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getBroadcast(
            context, 2,
            Intent(context, AuraInternalReceiver::class.java).setAction(AuraApi.ACTION_INTERNAL_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_aura)
            .setContentTitle(context.getString(R.string.notif_title))
            .setContentText(state.url)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setColor(0xFF00E5FF.toInt())
            .addAction(Notification.Action.Builder(null, context.getString(R.string.stop), stop).build())
        if (state.expiresAt != 0L) {
            builder.setWhen(state.expiresAt)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setTimeoutAfter((state.expiresAt - System.currentTimeMillis()).coerceAtLeast(1000L))
        }
        context.getSystemService(NotificationManager::class.java).notify(ID_ACTIVE, builder.build())
    }

    fun cancelActive(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID_ACTIVE)
    }
}
