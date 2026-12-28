package com.berat.namazasistani

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

object PrayerNotifications {
    const val ALERT_CHANNEL_ID = "prayer_alerts"
    const val SERVICE_CHANNEL_ID = "prayer_voice_service"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL_ID,
                context.getString(R.string.notification_channel_alerts),
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = context.getString(R.string.app_subtitle) }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                SERVICE_CHANNEL_ID,
                context.getString(R.string.notification_channel_service),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
        )
    }

    fun serviceNotification(context: Context, message: String): Notification {
        val contentIntent = PendingIntent.getActivity(
            context,
            9001,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            context,
            9002,
            Intent(context, SpeechService::class.java).setAction(SpeechService.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(message)
            .setContentIntent(contentIntent)
            .addAction(R.drawable.ic_notification, context.getString(R.string.stop_adhan), stopIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }


    fun showPreparationReminder(context: Context, prayerKey: String, minutes: Int) {
        createChannels(context)
        val prayer = prayerName(context, prayerKey)
        val notificationId = 7200 + (prayerKey.hashCode() and 0x7fff)
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, WorshipHubActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val tasbihIntent = PendingIntent.getActivity(
            context,
            notificationId + 1,
            Intent(context, TasbihActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val quranIntent = PendingIntent.getActivity(
            context,
            notificationId + 2,
            Intent(context, QuranReaderActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val recitationIntent = PendingIntent.getActivity(
            context,
            notificationId + 3,
            Intent(context, QuranReaderActivity::class.java).putExtra("auto_play_recitation", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.preparation_title))
            .setContentText(context.getString(R.string.preparation_message, prayer, minutes))
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                context.getString(R.string.preparation_message, prayer, minutes)
            ))
            .setContentIntent(contentIntent)
            .addAction(R.drawable.ic_notification, context.getString(R.string.action_tasbih), tasbihIntent)
            .addAction(R.drawable.ic_notification, context.getString(R.string.action_quran), quranIntent)
            .addAction(R.drawable.ic_notification, context.getString(R.string.action_listen), recitationIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(notificationId, notification)
    }

    fun showFallback(context: Context, prayerKey: String, isReminder: Boolean, minutes: Int) {
        val prayerName = prayerName(context, prayerKey)
        val message = if (isReminder) {
            context.getString(R.string.voice_reminder_phrase, prayerName, minutes)
        } else {
            context.getString(R.string.voice_prayer_phrase, prayerName)
        }
        showMessageFallback(context, message)
    }

    fun showMessageFallback(context: Context, message: String) {
        createChannels(context)
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(message)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(5199, notification)
    }

    fun prayerName(context: Context, key: String): String = when (key) {
        "fajr" -> context.getString(R.string.prayer_fajr)
        "dhuhr" -> context.getString(R.string.prayer_dhuhr)
        "asr" -> context.getString(R.string.prayer_asr)
        "maghrib" -> context.getString(R.string.prayer_maghrib)
        "isha" -> context.getString(R.string.prayer_isha)
        else -> context.getString(R.string.app_name)
    }
}
