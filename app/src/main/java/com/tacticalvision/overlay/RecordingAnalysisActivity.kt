package com.tacticalvision.overlay

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class RecordingAnalysisActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val stopped = AtomicBoolean(false)
    private lateinit var status: TextView
    private lateinit var preview: ImageView
    private lateinit var progress: ProgressBar
    private lateinit var chooseButton: Button
    private var retriever: MediaMetadataRetriever? = null
    private var detector: com.google.mlkit.vision.pose.PoseDetector? = null
    private var lastPreview: Bitmap? = null

    private val lime = 0xFF9BFF65.toInt()
    private val white = 0xFFEAF3EC.toInt()
    private val muted = 0xFF9BAAA0.toInt()
    private val panelColor = 0xFF111A14.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildInterface()
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF070B08.toInt())
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(20), dp(22), dp(18))
            background = rounded(0xFF0D140F.toInt(), dp(0).toFloat(), 0xFF243629.toInt())
        }
        header.addView(label("TACTICAL  /  VISION", 12f, lime, true))
        header.addView(label("REPLAY LAB", 28f, white, true).apply {
            setPadding(0, dp(7), 0, dp(3))
        })
        header.addView(label("POST-MATCH INTELLIGENCE  •  OFFLINE ANALYSIS", 10f, muted, true))
        root.addView(header)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(22))
        }

        val statusCard = card()
        statusCard.addView(label("●  ANALYSIS STATUS", 11f, lime, true))
        status = label("READY  /  Bir maç kaydı seçerek analizi başlat.", 14f, white, true)
        status.setPadding(0, dp(10), 0, dp(8))
        statusCard.addView(status)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(lime)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0xFF29342C.toInt())
        }
        statusCard.addView(progress, LinearLayout.LayoutParams(-1, dp(5)))
        content.addView(statusCard, spaced(0, 0, 14))

        val previewCard = card()
        previewCard.addView(label("FRAME INSPECTOR", 11f, lime, true))
        previewCard.addView(label("Kayıttan örneklenen kareler burada görüntülenir.", 12f, muted, false).apply {
            setPadding(0, dp(5), 0, dp(12))
        })
        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = rounded(0xFF050806.toInt(), dp(12).toFloat(), 0xFF26372B.toInt())
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        previewCard.addView(preview, LinearLayout.LayoutParams(-1, dp(210)))
        content.addView(previewCard, spaced(0, 0, 14))

        val infoCard = card()
        infoCard.addView(label("DETECTION PROFILE", 11f, lime, true))
        infoCard.addView(label(
            "01  /  Görüntü yalnızca seçtiğin maç kaydından işlenir.\n" +
            "02  /  ML Kit Pose, görünür insan pozu noktalarını arar.\n" +
            "03  /  Yeterli eklem noktası bulunan kareler yeşil çerçeveyle işaretlenir.\n\n" +
            "NOT: Bu prototip oyuncu sınıflandırıcısı değildir. PUBG karakterlerini her karede doğru algılamayı garanti etmez; canlı maçta rakip takibi yapmaz.",
            12f, muted, false
        ).apply { setPadding(0, dp(10), 0, 0) })
        content.addView(infoCard, spaced(0, 0, 18))

        chooseButton = actionButton("KAYIT SEÇ  /  START SCAN", true) {
            val pick = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(android.content.Intent.CATEGORY_OPENABLE)
                type = "video/*"
            }
            startActivityForResult(pick, 5201)
        }
        content.addView(chooseButton, spaced(0, 0, 10))
        content.addView(actionButton("ANALİZİ DURDUR", false) {
            stopped.set(true)
            main.post { status.text = "STOPPED  /  Analiz durduruldu."; progress.isIndeterminate = false }
        })
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    @Deprecated("Legacy picker callback for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 5201 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            stopped.set(false)
            progress.progress = 0
            status.text = "LOADING  /  Video hazırlanıyor…"
            chooseButton.isEnabled = false
            executor.execute { analyzeVideo(uri) }
        }
    }

    private fun analyzeVideo(uri: Uri) {
        val localRetriever = MediaMetadataRetriever()
        var localDetector: com.google.mlkit.vision.pose.PoseDetector? = null
        try {
            localRetriever.setDataSource(this, uri)
            retriever = localRetriever
            val durationMs = localRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            if (durationMs <= 0L) throw IllegalArgumentException("Video süresi okunamadı.")
            val options = PoseDetectorOptions.Builder()
                .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
                .build()
            localDetector = PoseDetection.getClient(options)
            detector = localDetector
            val endMs = durationMs.coerceAtMost(90_000L)
            var timestamp = 0L
            var analyzed = 0
            var detectedFrames = 0
            while (timestamp < endMs && !stopped.get()) {
                val frame = localRetriever.getFrameAtTime(timestamp * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                if (frame != null) {
                    val pose = Tasks.await(localDetector.process(InputImage.fromBitmap(frame, 0)))
                    val points = pose.allPoseLandmarks
                        .filter { it.inFrameLikelihood >= 0.40f }
                        .map { it.position }
                    val boxes = if (points.size < 5) emptyList() else listOf(
                        RectF(
                            (points.minOf { it.x } - frame.width * 0.035f).coerceAtLeast(0f),
                            (points.minOf { it.y } - frame.height * 0.035f).coerceAtLeast(0f),
                            (points.maxOf { it.x } + frame.width * 0.035f).coerceAtMost(frame.width.toFloat()),
                            (points.maxOf { it.y } + frame.height * 0.035f).coerceAtMost(frame.height.toFloat())
                        )
                    )
                    if (boxes.isNotEmpty()) detectedFrames++
                    val annotated = frame.copy(Bitmap.Config.ARGB_8888, true)
                    val canvas = Canvas(annotated)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = lime
                        style = Paint.Style.STROKE
                        strokeWidth = (frame.width / 220f).coerceAtLeast(3f)
                    }
                    boxes.forEach { canvas.drawRoundRect(it, 10f, 10f, paint) }
                    analyzed++
                    val frameTime = timestamp
                    val percent = ((timestamp.toFloat() / endMs.toFloat()) * 100f).toInt().coerceIn(0, 100)
                    main.post {
                        if (!isFinishing && !stopped.get()) {
                            lastPreview?.let { if (it !== annotated && !it.isRecycled) it.recycle() }
                            lastPreview = annotated
                            preview.setImageBitmap(annotated)
                            progress.progress = percent
                            status.text = "SCANNING  /  ${frameTime / 1000}s of ${endMs / 1000}s\n" +
                                "Frames: $analyzed     Pose hits: $detectedFrames" +
                                if (durationMs > endMs) "\n90 saniye sınırı uygulandı." else ""
                        } else {
                            annotated.recycle()
                        }
                    }
                    frame.recycle()
                }
                timestamp += 750L
            }
            main.post {
                if (!isFinishing) {
                    status.text = if (stopped.get()) "STOPPED  /  Frames: $analyzed"
                    else "COMPLETE  /  Frames: $analyzed   •   Pose hits: $detectedFrames"
                    if (!stopped.get()) progress.progress = 100
                    chooseButton.isEnabled = true
                }
            }
        } catch (e: Exception) {
            main.post {
                if (!isFinishing) {
                    status.text = "ANALYSIS ERROR  /  ${e.cause?.message ?: e.message}"
                    chooseButton.isEnabled = true
                }
            }
        } finally {
            runCatching { localDetector?.close() }
            detector = null
            runCatching { localRetriever.release() }
            retriever = null
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(15), dp(15), dp(15), dp(15))
        background = rounded(panelColor, dp(15).toFloat(), 0xFF26382B.toInt())
    }

    private fun actionButton(text: String, primary: Boolean, action: () -> Unit) =
        Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(if (primary) 0xFF071008.toInt() else white)
            background = rounded(
                if (primary) lime else 0xFF1B261E.toInt(),
                dp(12).toFloat(),
                if (primary) null else 0xFF3A4B3D.toInt()
            )
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { action() }
        }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setLineSpacing(dp(3).toFloat(), 1f)
        }

    private fun rounded(color: Int, radius: Float, stroke: Int? = null) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun spaced(left: Int, top: Int, bottom: Int) =
        LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dp(left)
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        stopped.set(true)
        runCatching { detector?.close() }
        runCatching { retriever?.release() }
        lastPreview?.let { if (!it.isRecycled) it.recycle() }
        executor.shutdownNow()
        super.onDestroy()
    }
}
