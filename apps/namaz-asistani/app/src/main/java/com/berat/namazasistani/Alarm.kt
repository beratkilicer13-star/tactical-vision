package com.berat.namazasistani

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.util.Calendar
import java.util.Date

object AlarmScheduler {
    private const val PREFS = "settings"
    private const val PREF_SCHEDULED_IDS = "scheduled_alarm_ids"
    private const val ACTION_PRAYER_ALARM = "com.berat.namazasistani.PRAYER_ALARM"
    private const val DAYS_AHEAD = 7

    fun scheduleUpcoming(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        cancelPrevious(context, manager, prefs)
        if (!prefs.getBoolean("enabled", true)) {
            PrayerNotifications.cancelDailySchedule(context)
            return
        }

        val latitude = prefs.getString("latitude", null)?.toDoubleOrNull() ?: run {
            PrayerNotifications.cancelDailySchedule(context)
            return
        }
        val longitude = prefs.getString("longitude", null)?.toDoubleOrNull() ?: run {
            PrayerNotifications.cancelDailySchedule(context)
            return
        }
        if (!latitude.isFinite() || latitude !in -90.0..90.0 ||
            !longitude.isFinite() || longitude !in -180.0..180.0
        ) {
            PrayerNotifications.cancelDailySchedule(context)
            return
        }

        val method = prefs.getString("method", "TURKEY") ?: "MWL"
        val madhab = prefs.getString("madhab", "HANAFI") ?: "HANAFI"
        val reminderMinutes = prefs.getInt("reminder_minutes", 45).coerceIn(0, 60)
        val now = System.currentTimeMillis()
        val scheduledIds = linkedSetOf<Int>()

        for (dayOffset in 0 until DAYS_AHEAD) {
            val day = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val dailyTimes = runCatching {
                PrayerCalculator.times(latitude, longitude, day, method, madhab)
            }.getOrNull() ?: continue
            if (dayOffset == 0) PrayerNotifications.showDailySchedule(context, dailyTimes)

            dailyTimes.forEachIndexed { index, item ->
                val (key, prayerTime) = item
                if (!prefs.getBoolean("prayer_$key", true)) return@forEachIndexed

                if (prayerTime.time > now) {
                    val prayerId = stableId(day, index, reminder = false)
                    scheduleOne(context, manager, prayerId, key, prayerTime, false, 0)
                    scheduledIds.add(prayerId)
                }

                if (reminderMinutes > 0) {
                    val reminderAt = Date(prayerTime.time - reminderMinutes * 60_000L)
                    if (reminderAt.time > now) {
                        val reminderId = stableId(day, index, reminder = true)
                        scheduleOne(context, manager, reminderId, key, reminderAt, true, reminderMinutes)
                        scheduledIds.add(reminderId)
                    }
                }
            }
        }

        prefs.edit()
            .putStringSet(PREF_SCHEDULED_IDS, scheduledIds.map(Int::toString).toSet())
            .apply()
    }

    private fun stableId(day: Calendar, prayerIndex: Int, reminder: Boolean): Int {
        val dayKey = day.get(Calendar.YEAR) * 400 + day.get(Calendar.DAY_OF_YEAR)
        return dayKey * 10 + prayerIndex * 2 + if (reminder) 1 else 0
    }

    private fun pendingIntent(
        context: Context,
        id: Int,
        key: String? = null,
        reminder: Boolean = false,
        reminderMinutes: Int = 0
    ): PendingIntent {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION_PRAYER_ALARM
            data = Uri.parse("namazassistant://alarm/$id")
            if (key != null) {
                putExtra("prayer_key", key)
                putExtra("is_reminder", reminder)
                putExtra("reminder_minutes", reminderMinutes)
            }
        }
        return PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleOne(
        context: Context,
        manager: AlarmManager,
        id: Int,
        prayerKey: String,
        at: Date,
        isReminder: Boolean,
        reminderMinutes: Int
    ) {
        val pending = pendingIntent(context, id, prayerKey, isReminder, reminderMinutes)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.time, pending)
            } else {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.time, pending)
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.time, pending)
        }
    }

    private fun cancelPrevious(
        context: Context,
        manager: AlarmManager,
        prefs: android.content.SharedPreferences
    ) {
        val oldIds = prefs.getStringSet(PREF_SCHEDULED_IDS, emptySet()).orEmpty()
        oldIds.forEach { raw ->
            raw.toIntOrNull()?.let { id ->
                val pending = pendingIntent(context, id)
                manager.cancel(pending)
                pending.cancel()
            }
        }
        prefs.edit().remove(PREF_SCHEDULED_IDS).apply()
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val prayerKey = intent.getStringExtra("prayer_key") ?: return
        if (prayerKey !in PrayerCalculator.prayerKeys) return

        if (!prefs.getBoolean("enabled", true) || !prefs.getBoolean("prayer_$prayerKey", true)) {
            AlarmScheduler.scheduleUpcoming(context)
            return
        }

        val isReminder = intent.getBooleanExtra("is_reminder", false)
        val reminderMinutes = intent.getIntExtra("reminder_minutes", 0)
        if (isReminder) {
            PrayerNotifications.showPreparationReminder(context, prayerKey, reminderMinutes)
            AlarmScheduler.scheduleUpcoming(context)
            return
        }
        val serviceIntent = Intent(context, SpeechService::class.java).apply {
            putExtra("prayer_key", prayerKey)
            putExtra("is_reminder", isReminder)
            putExtra("reminder_minutes", reminderMinutes)
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (_: Exception) {
            PrayerNotifications.showFallback(context, prayerKey, isReminder, reminderMinutes)
        }

        AlarmScheduler.scheduleUpcoming(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                AlarmScheduler.scheduleUpcoming(context)
            }
        }
    }
}
