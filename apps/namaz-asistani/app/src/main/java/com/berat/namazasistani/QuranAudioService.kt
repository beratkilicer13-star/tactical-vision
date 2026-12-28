package com.berat.namazasistani

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat

class QuranAudioService : Service() {
    private var player: MediaPlayer? = null
    private var urls: ArrayList<String> = arrayListOf()
    private var index = 0
    private var reciter = ""
    private var surah = ""
    private var paused = false
    private var prepared = false
    private var generation = 0

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> togglePlayback()
            ACTION_STOP -> stopPlayback()
            ACTION_PLAY -> {
                val incoming = intent.getStringArrayListExtra(EXTRA_URLS).orEmpty()
                if (incoming.isEmpty()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                generation++
                releasePlayer()
                urls = ArrayList(incoming)
                index = 0
                reciter = intent.getStringExtra(EXTRA_RECITER).orEmpty()
                surah = intent.getStringExtra(EXTRA_SURAH).orEmpty()
                paused = false
                startForeground(NOTIFICATION_ID, notification("Tilavet hazırlanıyor…"))
                playCurrent(generation)
            }
        }
        return START_NOT_STICKY
    }

    private fun playCurrent(token: Int) {
        if (token != generation || index !in urls.indices) return
        val media = MediaPlayer()
        player = media
        prepared = false
        try {
            media.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            media.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build())
            media.setDataSource(urls[index])
            media.setOnPreparedListener {
                if (token != generation) { it.release(); return@setOnPreparedListener }
                prepared = true
                if (!paused) it.start()
                updateNotification(if (paused) "Duraklatıldı" else "Ayet ${index + 1} / ${urls.size}")
            }
            media.setOnCompletionListener {
                if (token != generation) return@setOnCompletionListener
                releasePlayer()
                index++
                if (index < urls.size) playCurrent(token) else stopPlayback()
            }
            media.setOnErrorListener { _, _, _ ->
                if (token == generation) stopPlayback()
                true
            }
            media.prepareAsync()
        } catch (_: Exception) {
            stopPlayback()
        }
    }

    private fun togglePlayback() {
        val active = player ?: return
        try {
            if (!prepared) {
                paused = !paused
                updateNotification(if (paused) "Duraklatıldı" else "Hazırlanıyor…")
                return
            }
            if (active.isPlaying) {
                active.pause()
                paused = true
                updateNotification("Duraklatıldı")
            } else {
                active.start()
                paused = false
                updateNotification("Ayet ${index + 1} / ${urls.size}")
            }
        } catch (_: Exception) { stopPlayback() }
    }

    private fun stopPlayback() {
        generation++
        releasePlayer()
        urls.clear()
        index = 0
        paused = false
        prepared = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releasePlayer() {
        val old = player
        player = null
        prepared = false
        runCatching { old?.setOnCompletionListener(null); old?.setOnErrorListener(null); old?.release() }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Kur’an tilaveti", NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false); description = "Arka planda Kur’an dinleme kontrolleri" }
            )
        }
    }

    private fun notification(line: String): Notification {
        val open = PendingIntent.getActivity(this, 811,
            Intent(this, QuranReaderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val toggle = PendingIntent.getService(this, 812,
            Intent(this, QuranAudioService::class.java).setAction(ACTION_TOGGLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 813,
            Intent(this, QuranAudioService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Kur’an dinleniyor")
            .setContentText("$surah • $reciter • $line")
            .setContentIntent(open)
            .addAction(R.drawable.ic_notification, if (paused) "Devam et" else "Duraklat", toggle)
            .addAction(R.drawable.ic_notification, "Durdur", stop)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(line: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(line))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_PLAY = "com.berat.namazasistani.quran.PLAY"
        const val ACTION_TOGGLE = "com.berat.namazasistani.quran.TOGGLE"
        const val ACTION_STOP = "com.berat.namazasistani.quran.STOP"
        const val EXTRA_URLS = "audio_urls"
        const val EXTRA_RECITER = "reciter_name"
        const val EXTRA_SURAH = "surah_name"
        private const val CHANNEL = "quran_background_audio"
        private const val NOTIFICATION_ID = 7401
    }
}