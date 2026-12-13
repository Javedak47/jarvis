package com.jarvis.assistant.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.jarvis.assistant.R
import com.jarvis.assistant.Settings
import com.jarvis.assistant.ui.MainActivity

/**
 * Android 14+ restricts starting a microphone foreground service directly from BOOT_COMPLETED.
 * Do not try to bypass that restriction. Notify the user; a tap opens the visible app, which can
 * legally request/start the microphone service while in the foreground.
 */
class BootReceiver : BroadcastReceiver() {
    internal fun shouldPrompt(action: String?, startOnBoot: Boolean, switchedOn: Boolean): Boolean =
        action == Intent.ACTION_BOOT_COMPLETED && startOnBoot && switchedOn

    internal fun needsNotificationPermission(sdkInt: Int, granted: Boolean): Boolean =
        sdkInt >= 33 && !granted

    override fun onReceive(context: Context, intent: Intent) {
        val settings = Settings(context)
        if (!shouldPrompt(intent.action, settings.startOnBoot, settings.switchedOn)) return

        val manager = context.getSystemService(NotificationManager::class.java)
        val channelId = "jarvis_boot"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, context.getString(R.string.boot_channel), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }

        if (needsNotificationPermission(
                Build.VERSION.SDK_INT,
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            )) {
            // Notifications are optional. The app remains switched on in settings and can be started manually.
            return
        }

        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_START_AFTER_BOOT, true)
        val pending = PendingIntent.getActivity(
            context, 701, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(context.getString(R.string.boot_title))
            .setContentText(context.getString(R.string.boot_message))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(701, notification)
    }
}
