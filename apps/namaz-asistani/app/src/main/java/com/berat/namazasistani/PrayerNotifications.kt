package com.berat.namazasistani

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.RingtoneManager
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object PrayerNotifications {
    const val ALERT_CHANNEL_ID = "prayer_alerts_v4"
    const val SERVICE_CHANNEL_ID = "prayer_voice_service"
    const val SCHEDULE_CHANNEL_ID = "prayer_schedule_status"
    private const val DAILY_SCHEDULE_ID = 7100
    private val keys = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
    private val arabicNames = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
    private val turkishNames = listOf("Sabah", "Öğle", "İkindi", "Akşam", "Yatsı")

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL_ID,
                context.getString(R.string.notification_channel_alerts),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.app_subtitle)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 3600, 220, 3600, 220, 4800)
                enableLights(true)
                lightColor = Color.rgb(131, 169, 143)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                SCHEDULE_CHANNEL_ID,
                context.getString(R.string.notification_channel_schedule),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                SERVICE_CHANNEL_ID,
                context.getString(R.string.notification_channel_service),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
        )
    }

    fun showDailySchedule(context: Context, todayTimes: List<Pair<String, Date>>) {
        if (todayTimes.isEmpty()) return
        createChannels(context)
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val latitude = prefs.getString("latitude", null)?.toDoubleOrNull() ?: return
        val longitude = prefs.getString("longitude", null)?.toDoubleOrNull() ?: return
        val method = prefs.getString("method", "TURKEY") ?: "MWL"
        val madhab = prefs.getString("madhab", "HANAFI") ?: "HANAFI"
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val tomorrowTimes = runCatching {
            PrayerCalculator.times(latitude, longitude, tomorrow, method, madhab).associate { it.first to it.second }
        }.getOrDefault(emptyMap())
        val activeIndex = todayTimes.indexOfLast { it.second.time <= now }.let { if (it < 0) 4 else it }
        val remote = RemoteViews(context.packageName, R.layout.notification_prayer_schedule)
        remote.setTextViewText(R.id.schedule_title, context.getString(R.string.notification_schedule_title))
        remote.setTextViewText(R.id.schedule_subtitle, context.getString(R.string.notification_schedule_subtitle))
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val rowIds = listOf(
            intArrayOf(R.id.prayer_row_0, R.id.prayer_name_0, R.id.prayer_turkish_0, R.id.prayer_time_0, R.id.prayer_countdown_0),
            intArrayOf(R.id.prayer_row_1, R.id.prayer_name_1, R.id.prayer_turkish_1, R.id.prayer_time_1, R.id.prayer_countdown_1),
            intArrayOf(R.id.prayer_row_2, R.id.prayer_name_2, R.id.prayer_turkish_2, R.id.prayer_time_2, R.id.prayer_countdown_2),
            intArrayOf(R.id.prayer_row_3, R.id.prayer_name_3, R.id.prayer_turkish_3, R.id.prayer_time_3, R.id.prayer_countdown_3),
            intArrayOf(R.id.prayer_row_4, R.id.prayer_name_4, R.id.prayer_turkish_4, R.id.prayer_time_4, R.id.prayer_countdown_4)
        )
        keys.forEachIndexed { index, key ->
            val today = todayTimes.firstOrNull { it.first == key }?.second ?: return@forEachIndexed
            val target = if (today.time > now) today else tomorrowTimes[key] ?: today
            val ids = rowIds[index]
            val active = index == activeIndex
            remote.setInt(ids[0], "setBackgroundResource", if (active) R.drawable.notification_prayer_active else R.drawable.notification_prayer_idle)
            remote.setTextColor(ids[1], Color.rgb(231, 237, 232))
            remote.setTextColor(ids[2], Color.rgb(154, 168, 159))
            remote.setTextColor(ids[3], Color.rgb(231, 237, 232))
            remote.setTextColor(ids[4], Color.rgb(131, 169, 143))
            remote.setTextViewText(ids[1], arabicNames[index])
            remote.setTextViewText(ids[2], turkishNames[index])
            remote.setTextViewText(ids[3], timeFormat.format(today))
            val elapsedBase = SystemClock.elapsedRealtime() + (target.time - now).coerceAtLeast(0L)
            remote.setChronometer(ids[4], elapsedBase, "%s", true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) remote.setChronometerCountDown(ids[4], true)
        }
        val openIntent = PendingIntent.getActivity(
            context, DAILY_SCHEDULE_ID,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, SCHEDULE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_schedule_title))
            .setContentText(context.getString(R.string.notification_schedule_subtitle))
            .setCustomContentView(remote)
            .setCustomBigContentView(remote)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setColor(Color.rgb(131, 169, 143))
            .build()
        context.getSystemService(NotificationManager::class.java).notify(DAILY_SCHEDULE_ID, notification)
    }

    @Suppress("DEPRECATION")
    fun vibrateForAdhan(context: Context) {
        val pattern = longArrayOf(0, 3600, 220, 3600, 220, 4800)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(android.os.VibratorManager::class.java)
                manager.defaultVibrator.vibrate(
                    android.os.VibrationEffect.createWaveform(pattern, intArrayOf(0, 255, 0, 255, 0, 255), -1)
                )
            } else {
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
                } else {
                    vibrator.vibrate(pattern, -1)
                }
            }
        }
    }

    fun cancelDailySchedule(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(DAILY_SCHEDULE_ID)
    }

    fun serviceNotification(context: Context, message: String): Notification {
        val contentIntent = PendingIntent.getActivity(
            context, 9001, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            context, 9002,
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
            context, notificationId, Intent(context, WorshipHubActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val tasbihIntent = PendingIntent.getActivity(
            context, notificationId + 1, Intent(context, TasbihActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val quranIntent = PendingIntent.getActivity(
            context, notificationId + 2, Intent(context, QuranReaderActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val recitationIntent = PendingIntent.getActivity(
            context, notificationId + 3,
            Intent(context, QuranReaderActivity::class.java).putExtra("auto_play_recitation", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val message = context.getString(R.string.preparation_message, prayer, minutes)
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.preparation_title))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(contentIntent)
            .addAction(R.drawable.ic_notification, context.getString(R.string.action_tasbih), tasbihIntent)
            .addAction(R.drawable.ic_notification, context.getString(R.string.action_quran), quranIntent)
            .addAction(R.drawable.ic_notification, context.getString(R.string.action_listen), recitationIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setColor(Color.rgb(131, 169, 143))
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
            .setDefaults(NotificationCompat.DEFAULT_ALL)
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
