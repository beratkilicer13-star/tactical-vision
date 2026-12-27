package com.tacticalvision.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.drawable.GradientDrawable
import android.content.pm.ServiceInfo
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlin.math.abs

class OverlayService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_STOP = "com.tacticalvision.overlay.STOP"
        private const val CHANNEL_ID = "tactical_vision_capture"
        private const val NOTIFICATION_ID = 7301
    }

    private lateinit var windowManager: WindowManager
    private lateinit var workerThread: HandlerThread
    private lateinit var worker: Handler
    private val detector = AttackDirectionDetector()
    private val sceneAnalyzer = SceneVisibilityAnalyzer()
    private val performanceAnalyzer = LivePerformanceAnalyzer()
    private val motionAnalyzer = ScreenMotionAnalyzer()
    private val gameTextAnalyzer = GameTextAnalyzer()
    private var aiChatClient: AiChatClient? = null
    private var textToSpeech: TextToSpeech? = null
    private var voiceInput: VoiceInputController? = null
    @Volatile private var speechReady = false
    @Volatile private var lastSpokenLabel = ""
    @Volatile private var lastSpokenAtMs = 0L
    @Volatile private var latestMotion: ScreenMotionAnalyzer.MotionStatus? = null
    @Volatile private var latestScene: SceneVisibilityAnalyzer.SceneStatus? = null
    @Volatile private var latestDetection: AttackDirectionDetector.Detection? = null
    @Volatile private var latestMetrics: LivePerformanceAnalyzer.Metrics? = null
    @Volatile private var latestGameText: GameTextAnalyzer.GameTextStatus? = null
    @Volatile private var voiceEnabled = false

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var drawingView: DirectionOverlayView? = null
    private var controlsView: LinearLayout? = null
    private var controlLabel: TextView? = null
    private var voiceLabel: TextView? = null
    private var drawingParams: WindowManager.LayoutParams? = null
    private var controlsParams: WindowManager.LayoutParams? = null
    @Volatile private var analysisEnabled = true
    @Volatile private var shuttingDown = false
    @Volatile private var lastAnalysisAtMs = 0L

    override fun onCreate() {
        super.onCreate()
        textToSpeech = TextToSpeech(applicationContext, this)
        aiChatClient = AiChatClient(applicationContext)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val languageResult = textToSpeech?.setLanguage(Locale("tr", "TR"))
            speechReady = languageResult != TextToSpeech.LANG_MISSING_DATA &&
                languageResult != TextToSpeech.LANG_NOT_SUPPORTED
            textToSpeech?.setSpeechRate(1.05f)
            textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == "tv_companion_reply") {
                        Handler(mainLooper).post {
                            if (voiceEnabled && !shuttingDown) {
                                voiceLabel?.text = "DİNLE"
                                voiceInput?.start()
                            }
                        }
                    }
                }
                override fun onError(utteranceId: String?) {
                    if (utteranceId == "tv_companion_reply") {
                        Handler(mainLooper).post {
                            if (voiceEnabled && !shuttingDown) voiceLabel?.text = "MIC"
                        }
                    }
                }
            })
        }
    }

    private fun announceDirection(label: String, confidence: Float) {
        if (!speechReady || shuttingDown || !analysisEnabled) return
        val now = System.currentTimeMillis()
        val changed = label != lastSpokenLabel
        val cooldown = if (changed) 1100L else 2600L
        if (now - lastSpokenAtMs < cooldown) return
        lastSpokenLabel = label
        lastSpokenAtMs = now
        val certainty = if (confidence >= 0.7f) "belirgin" else "zayıf"
        textToSpeech?.speak(
            "Hasar göstergesi: $label. $certainty sinyal.",
            TextToSpeech.QUEUE_FLUSH,
            null,
            "tv_damage_direction"
        )
    }

    private fun toggleVoice() {
        if (voiceEnabled) {
            voiceEnabled = false
            voiceInput?.stop()
            voiceLabel?.text = "MIC"
            voiceLabel?.setTextColor(0xFFE8F4EB.toInt())
            speak("Sesli asistan kapatıldı.")
            return
        }
        if (!speechReady) {
            voiceLabel?.text = "TTS?"
            return
        }
        voiceEnabled = true
        voiceLabel?.text = "DİNLE"
        voiceLabel?.setTextColor(0xFF8DFF6A.toInt())
        if (voiceInput == null) {
            voiceInput = VoiceInputController(
                applicationContext,
                onText = { text ->
                    if (!voiceEnabled || shuttingDown) return@VoiceInputController
                    voiceLabel?.text = "AI…"
                    aiChatClient?.send(text, buildLiveContext()) { result ->
                        if (!voiceEnabled || shuttingDown) return@send
                        val answer = result.getOrElse { error ->
                            buildCoachReply(text) + " NEXORA bağlantısı başarısız: ${error.message ?: "ağ hatası"}."
                        }
                        voiceLabel?.text = "YANIT"
                        speak(answer)
                    } ?: run {
                        voiceLabel?.text = "YANIT"
                        speak(buildCoachReply(text))
                    }
                },
                onState = { state ->
                    if (voiceEnabled && !shuttingDown) {
                        voiceLabel?.text = if (state.startsWith("Dinliyorum")) "DİNLE" else "…"
                    }
                }
            )
        }
        voiceInput?.start()
    }

    private fun buildLiveContext(): String {
        val now = System.currentTimeMillis()
        val parts = mutableListOf<String>()
        latestMotion?.let { parts.add("Kamera hareketi: ${it.label}, puan ${it.score}/100") }
        latestScene?.let { parts.add("Görüntü görünürlüğü: ${it.label}") }
        latestMetrics?.let { parts.add("Analiz performansı: ${it.fps.toInt()} FPS, ${it.processingMs} ms") }
        latestDetection?.takeIf { now - it.timestampMs < 3000L }?.let {
            parts.add("Ekrandaki hasar göstergesi yönü: ${it.label}, güven ${(it.confidence * 100).toInt()}%")
        }
        latestGameText?.takeIf { now - it.timestampMs < 8000L }?.let {
            parts.add("Ekranda OCR ile okunan yazılar: ${it.summary()}")
        }
        return parts.joinToString("\n")
    }

    private fun buildCoachReply(question: String): String {
        val q = question.lowercase(Locale("tr", "TR"))
        val motion = latestMotion
        val scene = latestScene
        val hit = latestDetection?.takeIf { System.currentTimeMillis() - it.timestampMs < 2500L }
        val stats = latestMetrics
        return when {
            q.contains("durum") || q.contains("nasıl") || q.contains("analiz") ->
                "Canlı analiz açık. Kamera hareketi: ${motion?.label ?: "ölçülüyor"}. " +
                    "Görüntü: ${scene?.label ?: "ölçülüyor"}. " +
                    "Analiz hızı: ${stats?.fps?.toInt() ?: 0} FPS."
            q.contains("ekranda") || q.contains("yaz") || q.contains("bildirim") || q.contains("öldürme") || q.contains("kill") -> {
                val visibleText = latestGameText?.takeIf { System.currentTimeMillis() - it.timestampMs < 8000L }
                if (visibleText != null) "Ekranda okuyabildiğim yazılar: ${visibleText.summary()}."
                else "Son birkaç saniyede okunabilir oyun yazısı algılayamadım."
            }
            q.contains("hasar") || q.contains("nereden") || q.contains("sık") || q.contains("ateş") ->
                if (hit != null) "Ekrandaki hasar göstergesi ${hit.label} yönünü işaret ediyor. Güven seviyesi yaklaşık yüzde ${(hit.confidence * 100).toInt()}."
                else "Şu anda güvenilir bir kırmızı hasar göstergesi algılamıyorum. Sadece ekranda görünen ipuçlarını yorumlayabilirim."
            q.contains("nişan") || q.contains("aim") || q.contains("hedef") ->
                "Şu an gerçek isabet veya hedef takibi ölçmüyorum. Kamera hareket göstergesi ${motion?.label ?: "henüz hazır değil"}. Nişangâhı kontrollü tut ve hedefi ekranda gördüğünde küçük düzeltmeler yap."
            q.contains("saldır") || q.contains("push") || q.contains("gir") ->
                "Yalnızca mevcut görüntüden kesin çatışma kararı veremem. Önce siperini ve kaçış yolunu kontrol et; açık alanda gereksiz bekleme."
            q.contains("merhaba") || q.contains("selam") ->
                "Merhaba. Canlı analiz verilerini takip ediyorum. Bana durumunu, hasar yönünü veya nişanını sorabilirsin."
            else ->
                "Seni duydum: $question. Şimdilik yerel taktik komutlarını ve canlı analiz verilerini yorumlayabiliyorum. Daha doğal sohbet için sonraki aşamada dil modeli bağlantısı ekleyeceğiz."
        }
    }

    private fun speak(text: String) {
        if (!speechReady || shuttingDown) return
        val utteranceId = if (voiceEnabled) "tv_companion_reply" else "tv_system_notice"
        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (projection != null) return START_STICKY

        val resultCode = intent?.getIntExtra(MainActivity.EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = getResultData(intent)
        if (resultCode == 0 || resultData == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannel()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
            }
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            startCapture()
            addOverlayWindows()
        } catch (error: Exception) {
            android.util.Log.e("TacticalVision", "Unable to start overlay capture", error)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun getResultData(intent: Intent?): Intent? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(MainActivity.EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(MainActivity.EXTRA_RESULT_DATA)
        }
    }

    private fun startCapture() {
        workerThread = HandlerThread("tv-screen-analyzer").apply { start() }
        worker = Handler(workerThread.looper)
        val metrics = resources.displayMetrics
        val screenWidth = metrics.widthPixels.coerceAtLeast(1)
        val screenHeight = metrics.heightPixels.coerceAtLeast(1)
        val captureWidth = screenWidth.coerceAtMost(480).coerceAtLeast(240)
        val captureHeight = (screenHeight.toFloat() * captureWidth / screenWidth).toInt().coerceAtLeast(240)

        imageReader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 3)
        imageReader?.setOnImageAvailableListener({ reader ->
            var image: android.media.Image? = null
            try {
                image = reader.acquireLatestImage()
                val now = System.currentTimeMillis()
                if (image != null && analysisEnabled && !shuttingDown && now - lastAnalysisAtMs >= 70L) {
                    lastAnalysisAtMs = now
                    val frameStartedAt = now
                    val motionStatus = motionAnalyzer.analyze(image)
                    latestMotion = motionStatus
                    runOnOverlayThread { drawingView?.setMotionStatus(motionStatus) }
                    val sceneStatus = sceneAnalyzer.analyze(image)
                    latestScene = sceneStatus
                    runOnOverlayThread { drawingView?.setSceneStatus(sceneStatus) }
                    gameTextAnalyzer.analyze(image) { textStatus -> latestGameText = textStatus }
                    val result = detector.analyze(image)
                    if (result != null) {
                        latestDetection = result
                        announceDirection(result.label, result.confidence)
                        runOnOverlayThread { drawingView?.setDetection(result) }
                    } else {
                        runOnOverlayThread { drawingView?.invalidate() }
                    }
                    val frameMetrics = performanceAnalyzer.recordFrame(frameStartedAt, System.currentTimeMillis())
                    latestMetrics = frameMetrics
                    runOnOverlayThread { drawingView?.setPerformanceMetrics(frameMetrics) }
                }
            } catch (error: Exception) {
                android.util.Log.w("TacticalVision", "Frame analysis skipped", error)
            } finally {
                image?.close()
            }
        }, worker)

        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                if (!shuttingDown) stopSelf()
            }
        }, worker)

        virtualDisplay = projection?.createVirtualDisplay(
            "TacticalVisionCapture",
            captureWidth,
            captureHeight,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            worker
        )
    }

    private fun addOverlayWindows() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        drawingView = DirectionOverlayView(this)
        drawingParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        windowManager.addView(drawingView, drawingParams)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(0xE9101711.toInt(), 24f)
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }
        val toggle = TextView(this).apply {
            text = "TV ON"
            textSize = 12f
            setTextColor(0xFF8DFF6A.toInt())
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }
        val mic = TextView(this).apply {
            text = "MIC"
            textSize = 12f
            setTextColor(0xFFE8F4EB.toInt())
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }
        val close = TextView(this).apply {
            text = "×"
            textSize = 19f
            setTextColor(0xFFE8F4EB.toInt())
            setPadding(dp(10), dp(3), dp(8), dp(3))
        }
        controls.addView(toggle)
        controls.addView(mic)
        controls.addView(close)
        controlsView = controls
        controlLabel = toggle
        voiceLabel = mic

        controlsParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(110)
        }
        makeDraggable(controls, controlsParams!!)
        windowManager.addView(controls, controlsParams)
    }

    private fun makeDraggable(view: View, params: WindowManager.LayoutParams) {
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) + abs(dy) > dp(5)) dragged = true
                    if (dragged) {
                        params.x = (startX + dx).coerceAtLeast(0)
                        params.y = (startY + dy).coerceAtLeast(0)
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        val x = event.x
                        when {
                            x < view.width * 0.40f -> toggleAnalysis()
                            x < view.width * 0.79f -> toggleVoice()
                            else -> stopSelf()
                        }
                    }
                    true
                }
                else -> true
            }
        }
    }

    private fun toggleAnalysis() {
        analysisEnabled = !analysisEnabled
        drawingView?.setEnabledState(analysisEnabled)
        controlLabel?.text = if (analysisEnabled) "TV ON" else "TV OFF"
        controlLabel?.setTextColor(if (analysisEnabled) 0xFF8DFF6A.toInt() else 0xFFFF7777.toInt())
    }

    private fun runOnOverlayThread(action: () -> Unit) {
        if (shuttingDown) return
        runCatching { drawingView?.post { if (!shuttingDown) action() } }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, OverlayService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this, 7302, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openPending = PendingIntent.getActivity(
            this, 7303, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID)
        else Notification.Builder(this)
        return builder
            .setContentTitle("TACTICAL VISION aktif")
            .setContentText("Canlı ekran analizi ve sesli asistan hazır")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Durdur", stopPending)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Tactical Vision ekran analizi", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Oyun ekranı analiz servisi ve sesli asistan" }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    private fun rounded(color: Int, radiusDp: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp.toInt()).toFloat()
        setStroke(dp(1), 0xFF334638.toInt())
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        shuttingDown = true
        voiceEnabled = false
        runCatching { voiceInput?.destroy() }
        voiceInput = null
        performanceAnalyzer.reset()
        motionAnalyzer.reset()
        gameTextAnalyzer.close()
        runCatching { aiChatClient?.close() }
        aiChatClient = null
        latestGameText = null
        latestMotion = null
        latestScene = null
        latestDetection = null
        latestMetrics = null
        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { projection?.stop() }
        speechReady = false
        runCatching { textToSpeech?.stop() }
        runCatching { textToSpeech?.shutdown() }
        textToSpeech = null
        runCatching { if (::windowManager.isInitialized) drawingView?.let { windowManager.removeView(it) } }
        runCatching { if (::windowManager.isInitialized) controlsView?.let { windowManager.removeView(it) } }
        if (::workerThread.isInitialized) runCatching { workerThread.quitSafely() }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        super.onDestroy()
    }
}