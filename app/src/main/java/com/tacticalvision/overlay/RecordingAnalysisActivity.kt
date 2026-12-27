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
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetectorOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class RecordingAnalysisActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val stopped = AtomicBoolean(false)
    private lateinit var status: TextView
    private lateinit var preview: ImageView
    private var retriever: MediaMetadataRetriever? = null
    private var detector: com.google.mlkit.vision.pose.PoseDetector? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(18, 18, 18, 18)
            setBackgroundColor(0xFF090D0B.toInt())
        }
        val title = TextView(this).apply {
            text = "KAYIT ANALİZİ"
            textSize = 22f
            setTextColor(0xFFE8F4EB.toInt())
        }
        status = TextView(this).apply {
            text = "PUBG maç kaydını seç. Görüntüde algılanan insan pozları yeşil çerçeveyle işaretlenir."
            textSize = 14f
            setTextColor(0xFFB7C8BC.toInt())
            setPadding(0, 16, 0, 16)
        }
        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val choose = Button(this).apply {
            text = "VİDEO KAYDI SEÇ"
            setOnClickListener {
                val pick = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(android.content.Intent.CATEGORY_OPENABLE)
                    type = "video/*"
                }
                startActivityForResult(pick, 5201)
            }
        }
        val stop = Button(this).apply {
            text = "ANALİZİ DURDUR"
            setOnClickListener { stopped.set(true); status.text = "Analiz durduruldu." }
        }
        root.addView(title)
        root.addView(status)
        root.addView(preview, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(choose, LinearLayout.LayoutParams(-1, -2))
        root.addView(stop, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    @Deprecated("Legacy picker callback for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 5201 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            stopped.set(false)
            status.text = "Video hazırlanıyor…"
            executor.execute { analyzeVideo(uri) }
        }
    }

    private fun analyzeVideo(uri: Uri) {
        val localRetriever = MediaMetadataRetriever()
        try {
            localRetriever.setDataSource(this, uri)
            retriever = localRetriever
            val durationMs = localRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            if (durationMs <= 0L) throw IllegalArgumentException("Video süresi okunamadı.")
            val options = PoseDetectorOptions.Builder()
                .setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE)
                .build()
            val localDetector = PoseDetection.getClient(options)
            detector = localDetector
            val endMs = durationMs.coerceAtMost(90_000L)
            var timestamp = 0L
            var analyzed = 0
            while (timestamp < endMs && !stopped.get()) {
                val frame = localRetriever.getFrameAtTime(timestamp * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                if (frame != null) {
                    val poses = Tasks.await(localDetector.process(InputImage.fromBitmap(frame, 0)))
                    val boxes = poses.mapNotNull { pose ->
                        val points = pose.allPoseLandmarks
                            .filter { it.inFrameLikelihood >= 0.40f }
                            .map { it.position }
                        if (points.size < 5) null else RectF(
                            points.minOf { it.x }, points.minOf { it.y },
                            points.maxOf { it.x }, points.maxOf { it.y }
                        )
                    }
                    val annotated = frame.copy(Bitmap.Config.ARGB_8888, true)
                    val canvas = Canvas(annotated)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFF8DFF6A.toInt()
                        style = Paint.Style.STROKE
                        strokeWidth = (frame.width / 180f).coerceAtLeast(3f)
                    }
                    boxes.forEach { canvas.drawRoundRect(it, 8f, 8f, paint) }
                    analyzed++
                    val frameTime = timestamp
                    main.post {
                        if (!isFinishing && !stopped.get()) {
                            preview.setImageBitmap(annotated)
                            status.text = "Kayıt analizi: ${frameTime / 1000}s / ${endMs / 1000}s\n" +
                                "İncelenen kare: $analyzed  •  Görünen insan pozu: ${boxes.size}" +
                                if (durationMs > endMs) "\nPerformans için ilk 90 saniye incelendi." else ""
                        }
                    }
                    frame.recycle()
                }
                timestamp += 750L
            }
            main.post {
                if (!isFinishing) status.text = if (stopped.get()) "Analiz durduruldu. İncelenen kare: $analyzed"
                else "Analiz tamamlandı. İncelenen kare: $analyzed"
            }
            localDetector.close()
            detector = null
        } catch (e: Exception) {
            main.post { if (!isFinishing) status.text = "Analiz hatası: ${e.cause?.message ?: e.message}" }
        } finally {
            runCatching { localRetriever.release() }
            retriever = null
        }
    }

    override fun onDestroy() {
        stopped.set(true)
        runCatching { detector?.close() }
        runCatching { retriever?.release() }
        executor.shutdownNow()
        super.onDestroy()
    }
}
