package com.berat.namazasistani

import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

class SpeechService : Service(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var currentText = ""
    private var latestStartId = 0

    override fun onCreate() {
        super.onCreate()
        PrayerNotifications.createChannels(this)
        tts = TextToSpeech(this, this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        currentText = buildPhrase(intent)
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

        if (ready) speakCurrent()
        return START_NOT_STICKY
    }

    private fun buildPhrase(intent: Intent?): String {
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

    @Suppress("DEPRECATION")
    override fun onDestroy() {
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
        private const val TAG = "NamazAsistani"
        private const val NOTIFICATION_ID = 701
    }
}
