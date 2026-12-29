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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class QuranAudioService : Service() {
    private var player: MediaPlayer? = null
    private var urls: ArrayList<String> = arrayListOf()
    private var index = 0
    private var reciter = ""
    private var reciterId = "ar.alafasy"
    private var surah = ""
    private var paused = false
    private var prepared = false
    private var generation = 0
    private var playWholeQuran = false
    private var currentSurahNumber = 1
    private var trackRetries = 0
    private var surahRetries = 0
    private val handler = Handler(Looper.getMainLooper())
    private val network = Executors.newSingleThreadExecutor()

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
                playWholeQuran = false
                urls = ArrayList(incoming)
                index = 0
                trackRetries = 0
                reciter = intent.getStringExtra(EXTRA_RECITER).orEmpty()
                surah = intent.getStringExtra(EXTRA_SURAH).orEmpty()
                paused = false
                startForeground(NOTIFICATION_ID, notification("Tilavet hazırlanıyor…"))
                playCurrent(generation)
            }
            ACTION_PLAY_ALL -> {
                generation++
                releasePlayer()
                urls.clear()
                index = 0
                playWholeQuran = true
                currentSurahNumber = 1
                trackRetries = 0
                surahRetries = 0
                reciterId = intent.getStringExtra(EXTRA_RECITER_ID) ?: "ar.alafasy"
                reciter = intent.getStringExtra(EXTRA_RECITER).orEmpty()
                paused = false
                surah = "Sure 1 / 114"
                startForeground(NOTIFICATION_ID, notification("Kur’an hazırlanıyor…"))
                loadWholeQuranSurah(generation)
            }
        }
        return START_NOT_STICKY
    }

    private fun loadWholeQuranSurah(token: Int) {
        if (token != generation || !playWholeQuran) return
        surah = "Sure $currentSurahNumber / 114"
        updateNotification("Sure yükleniyor…")
        network.execute {
            try {
                val endpoint = "https://api.alquran.cloud/v1/surah/$currentSurahNumber/$reciterId"
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 20000
                    readTimeout = 30000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "NamazAsistaniAndroid/1.0")
                }
                val received = try {
                    if (connection.responseCode !in 200..299) {
                        throw IllegalStateException("Ses sunucusu HTTP " + connection.responseCode)
                    }
                    JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                } finally {
                    connection.disconnect()
                }
                if (received.optInt("code") != 200) throw IllegalStateException("Sure kaydı bulunamadı")
                val ayahs = received.getJSONObject("data").getJSONArray("ayahs")
                val found = ArrayList<String>(ayahs.length())
                for (i in 0 until ayahs.length()) {
                    val audio = ayahs.getJSONObject(i).optString("audio")
                    if (audio.startsWith("https://")) found.add(audio)
                }
                if (found.isEmpty()) throw IllegalStateException("Surede ses kaydı yok")
                handler.post {
                    if (token != generation || !playWholeQuran) return@post
                    urls = found
                    index = 0
                    trackRetries = 0
                    surahRetries = 0
                    playCurrent(token)
                }
            } catch (_: Exception) {
                handler.post {
                    if (token != generation || !playWholeQuran) return@post
                    if (surahRetries < MAX_RETRIES) {
                        surahRetries++
                        updateNotification("Bağlantı yenileniyor ($surahRetries/$MAX_RETRIES)…")
                        handler.postDelayed({ loadWholeQuranSurah(token) }, RETRY_DELAY_MS * surahRetries)
                    } else {
                        surahRetries = 0
                        currentSurahNumber++
                        if (currentSurahNumber <= 114) loadWholeQuranSurah(token) else stopPlayback()
                    }
                }
            }
        }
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
                updateNotification(if (paused) "Duraklatıldı" else "Ayet " + (index + 1) + " / " + urls.size)
            }
            media.setOnCompletionListener {
                if (token != generation) return@setOnCompletionListener
                releasePlayer()
                trackRetries = 0
                index++
                advanceOrContinue(token)
            }
            media.setOnErrorListener { _, _, _ ->
                if (token == generation) retryCurrentTrack(token)
                true
            }
            media.prepareAsync()
        } catch (_: Exception) {
            retryCurrentTrack(token)
        }
    }

    private fun retryCurrentTrack(token: Int) {
        if (token != generation) return
        releasePlayer()
        if (trackRetries < MAX_RETRIES) {
            trackRetries++
            updateNotification("Ses bağlantısı yenileniyor (" + trackRetries + "/" + MAX_RETRIES + ")…")
            handler.postDelayed({ playCurrent(token) }, RETRY_DELAY_MS * trackRetries)
        } else {
            trackRetries = 0
            index++
            advanceOrContinue(token)
        }
    }

    private fun advanceOrContinue(token: Int) {
        if (token != generation) return
        if (index < urls.size) {
            playCurrent(token)
        } else if (playWholeQuran && currentSurahNumber < 114) {
            currentSurahNumber++
            urls.clear()
            index = 0
            surahRetries = 0
            loadWholeQuranSurah(token)
        } else {
            stopPlayback()
        }
    }

    private fun togglePlayback() {
        val active = player
        try {
            if (active == null || !prepared) {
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
                updateNotification("Ayet " + (index + 1) + " / " + urls.size)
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
        playWholeQuran = false
        handler.removeCallbacksAndMessages(null)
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

    override fun onDestroy() {
        generation++
        handler.removeCallbacksAndMessages(null)
        releasePlayer()
        network.shutdownNow()
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.berat.namazasistani.quran.PLAY"
        const val ACTION_PLAY_ALL = "com.berat.namazasistani.quran.PLAY_ALL"
        const val ACTION_TOGGLE = "com.berat.namazasistani.quran.TOGGLE"
        const val ACTION_STOP = "com.berat.namazasistani.quran.STOP"
        const val EXTRA_URLS = "audio_urls"
        const val EXTRA_RECITER = "reciter_name"
        const val EXTRA_RECITER_ID = "reciter_id"
        const val EXTRA_SURAH = "surah_name"
        private const val CHANNEL = "quran_background_audio"
        private const val NOTIFICATION_ID = 7401
        private const val MAX_RETRIES = 3
        private const val RETRY_DELAY_MS = 1200L
    }
}