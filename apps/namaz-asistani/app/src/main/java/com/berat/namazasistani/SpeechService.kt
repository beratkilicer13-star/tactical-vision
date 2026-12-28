package com.berat.namazasistani

import android.app.Service
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

class SpeechService : Service(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var adhanPlayer: MediaPlayer? = null
    private var loudnessEnhancer: android.media.audiofx.LoudnessEnhancer? = null
    private var ready = false
    private var currentText = ""
    private var latestStartId = 0
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingAdhanStart: Runnable? = null

    override fun onCreate() {
        super.onCreate()
        PrayerNotifications.createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            pendingAdhanStart?.let(mainHandler::removeCallbacks)
            pendingAdhanStart = null
            releaseAdhanPlayer()
            tts?.stop()
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        // Keep the newest start ID so completion can stop the service after ignored duplicate starts.
        if (adhanPlayer?.isPlaying == true || pendingAdhanStart != null) {
            // Ignore repeated taps/duplicate alarm starts while the adhan is playing
            // or the pre-adhan vibration delay is still running.
            latestStartId = startId
            return START_NOT_STICKY
        }
        latestStartId = startId
        currentText = buildPhrase(intent)
        val isReminder = intent?.getBooleanExtra("is_reminder", false) == true
        val isTestAdhan = intent?.getBooleanExtra("test_adhan", false) == true
        val shouldPlayAdhan = isTestAdhan ||
            (intent?.getStringExtra("prayer_key") != null && !isReminder)
        val notificationText = currentText.ifBlank { getString(R.string.service_speaking) }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    PrayerNotifications.serviceNotification(this, notificationText),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, PrayerNotifications.serviceNotification(this, notificationText))
            }
        } catch (error: Exception) {
            Log.e(TAG, "Could not enter foreground state", error)
            PrayerNotifications.showMessageFallback(this, currentText)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        if (shouldPlayAdhan) {
            pendingAdhanStart?.let(mainHandler::removeCallbacks)
            PrayerNotifications.vibrateForAdhan(this)
            pendingAdhanStart = Runnable {
                pendingAdhanStart = null
                playAdhan(startId)
            }
            mainHandler.postDelayed(pendingAdhanStart!!, 1800L)
        } else {
            tts = TextToSpeech(this, this)
        }
        return START_NOT_STICKY
    }

    private fun buildPhrase(intent: Intent?): String {
        if (intent?.getBooleanExtra("test_adhan", false) == true) {
            return getString(R.string.service_playing_adhan)
        }
        if (intent?.getBooleanExtra("test_voice", false) == true) {
            return getString(R.string.voice_test_phrase)
        }
        val key = intent?.getStringExtra("prayer_key")
            ?: return getString(R.string.voice_test_phrase)
        val name = PrayerNotifications.prayerName(this, key)
        return if (intent.getBooleanExtra("is_reminder", false)) {
            getString(R.string.voice_reminder_phrase, name, intent.getIntExtra("reminder_minutes", 0))
        } else {
            getString(R.string.voice_prayer_phrase, name)
        }
    }

    private fun playAdhan(startId: Int) {
        try {
            val player = MediaPlayer.create(this, R.raw.adhan)
            if (player == null) {
                Log.e(TAG, "Bundled adhan audio could not be opened")
                startSpeechFallback()
                return
            }
            adhanPlayer = player
            // Route adhan through the device alarm stream, not the possibly-muted media stream.
            player.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setWakeMode(applicationContext, android.os.PowerManager.PARTIAL_WAKE_LOCK)
            player.setVolume(1.0f, 1.0f)
            runCatching {
                loudnessEnhancer = android.media.audiofx.LoudnessEnhancer(player.audioSessionId).apply {
                    setTargetGain(450) // +4.5 dB, with platform clipping protection.
                    enabled = true
                }
            }.onFailure { Log.w(TAG, "Hardware loudness enhancement unavailable", it) }
            player.setOnCompletionListener {
                releaseAdhanPlayer()
                stopSelfResult(latestStartId)
            }
            player.setOnErrorListener { _, what, extra ->
                Log.e(TAG, "Adhan playback error: $what/$extra")
                releaseAdhanPlayer()
                startSpeechFallback()
                true
            }
            player.start()
            Log.i(TAG, "Adhan playback started; duration=${player.duration}ms")
        } catch (error: Exception) {
            Log.e(TAG, "Could not play bundled adhan", error)
            releaseAdhanPlayer()
            startSpeechFallback()
        }
    }

    private fun startSpeechFallback() {
        if (tts == null) tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.e(TAG, "TextToSpeech initialization failed: $status")
            PrayerNotifications.showMessageFallback(
                this,
                currentText.ifBlank { getString(R.string.service_voice_unavailable) }
            )
            stopSelf()
            return
        }

        val engine = tts ?: return
        val requestedLocale = if (Locale.getDefault().language == "tr") {
            Locale("tr", "TR")
        } else {
            Locale.getDefault()
        }
        var languageResult = engine.setLanguage(requestedLocale)
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            languageResult = engine.setLanguage(Locale.getDefault())
            Log.w(TAG, "Preferred TTS voice unavailable; falling back to device language")
        }

        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            Log.e(TAG, "No supported TTS voice is installed")
            PrayerNotifications.showMessageFallback(
                this,
                currentText.ifBlank { getString(R.string.service_voice_unavailable) }
            )
            stopSelf()
            return
        }

        ready = true
        engine.setSpeechRate(1.0f)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                stopSelfResult(latestStartId)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                Log.e(TAG, "TTS playback error: $utteranceId")
                stopSelfResult(latestStartId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.e(TAG, "TTS playback error $errorCode: $utteranceId")
                stopSelfResult(latestStartId)
            }
        })
        speakCurrent()
    }

    private fun speakCurrent() {
        val engine = tts ?: return
        if (!ready || currentText.isBlank()) return
        val result = engine.speak(
            currentText,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "prayer-voice-$latestStartId"
        )
        if (result == TextToSpeech.ERROR) {
            Log.e(TAG, "TextToSpeech.speak returned ERROR")
            PrayerNotifications.showMessageFallback(this, currentText)
            stopSelfResult(latestStartId)
        }
    }

    private fun releaseAdhanPlayer() {
        runCatching { loudnessEnhancer?.enabled = false }
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        adhanPlayer?.setOnCompletionListener(null)
        adhanPlayer?.setOnErrorListener(null)
        adhanPlayer?.release()
        adhanPlayer = null
    }

    @Suppress("DEPRECATION")
    override fun onDestroy() {
        pendingAdhanStart?.let(mainHandler::removeCallbacks)
        pendingAdhanStart = null
        releaseAdhanPlayer()
        tts?.stop()
        tts?.shutdown()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(true)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.berat.namazasistani.action.STOP_ADHAN"
        private const val TAG = "NamazAsistani"
        private const val NOTIFICATION_ID = 701
    }
}
