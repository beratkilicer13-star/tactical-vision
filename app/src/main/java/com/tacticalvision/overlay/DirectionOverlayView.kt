package com.tacticalvision.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class DirectionOverlayView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * resources.displayMetrics.scaledDensity
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 90, 15, 20)
        style = Paint.Style.FILL
    }
    private val sceneBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 12, 25, 17)
        style = Paint.Style.FILL
    }
    private val sceneTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * resources.displayMetrics.scaledDensity
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 75, 75)
        style = Paint.Style.FILL
    }

    @Volatile private var detection: AttackDirectionDetector.Detection? = null
    @Volatile private var sceneStatus: SceneVisibilityAnalyzer.SceneStatus? = null
    @Volatile private var performanceMetrics: LivePerformanceAnalyzer.Metrics? = null
    @Volatile private var motionStatus: ScreenMotionAnalyzer.MotionStatus? = null
    @Volatile private var enabled = true

    fun setDetection(value: AttackDirectionDetector.Detection?) {
        detection = value
        postInvalidateOnAnimation()
    }

    fun setSceneStatus(value: SceneVisibilityAnalyzer.SceneStatus) {
        sceneStatus = value
        postInvalidateOnAnimation()
    }

    fun setMotionStatus(value: ScreenMotionAnalyzer.MotionStatus) {
        motionStatus = value
        postInvalidateOnAnimation()
    }

    fun setPerformanceMetrics(value: LivePerformanceAnalyzer.Metrics) {
        performanceMetrics = value
        postInvalidateOnAnimation()
    }

    fun setEnabledState(value: Boolean) {
        enabled = value
        if (!value) {
            detection = null
            sceneStatus = null
            performanceMetrics = null
            motionStatus = null
        }
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!enabled) return
        val motion = motionStatus
        if (motion != null && System.currentTimeMillis() - motion.timestampMs < 1800L) {
            val label = "KAMERA  ${motion.label}  ${motion.score}%"
            val padding = 9f * density
            val boxHeight = 28f * density
            val boxWidth = sceneTextPaint.measureText(label) + padding * 2
            val left = 14f * density
            val top = 53f * density
            canvas.drawRoundRect(RectF(left, top, left + boxWidth, top + boxHeight), 8f * density, 8f * density, sceneBoxPaint)
            canvas.drawText(label, left + padding, top + boxHeight * 0.66f, sceneTextPaint)
        }

        val metrics = performanceMetrics
        if (metrics != null && System.currentTimeMillis() - metrics.timestampMs < 1800L) {
            val label = "LIVE  ${metrics.fps.toInt()} FPS  •  ${metrics.processingMs} ms"
            val padding = 9f * density
            val boxHeight = 29f * density
            val boxWidth = sceneTextPaint.measureText(label) + padding * 2
            val left = 14f * density
            val top = 18f * density
            canvas.drawRoundRect(RectF(left, top, left + boxWidth, top + boxHeight), 8f * density, 8f * density, sceneBoxPaint)
            canvas.drawText(label, left + padding, top + boxHeight * 0.66f, sceneTextPaint)
        }

        val status = sceneStatus
        if (status != null && System.currentTimeMillis() - status.timestampMs < 1800L) {
            val label = "GÖRÜŞ: ${status.label}"
            val padding = 10f * density
            val boxHeight = 32f * density
            val boxWidth = sceneTextPaint.measureText(label) + padding * 2
            val left = (width - boxWidth) / 2f
            val top = 18f * density
            canvas.drawRoundRect(
                RectF(left, top, left + boxWidth, top + boxHeight),
                9f * density, 9f * density, sceneBoxPaint
            )
            canvas.drawText(label, left + padding, top + boxHeight * 0.66f, sceneTextPaint)
        }

        val hit = detection ?: return
        if (System.currentTimeMillis() - hit.timestampMs > 900L) {
            detection = null
            return
        }

        // Place a compact indicator at the nearest screen edge; never draw across the center.
        val margin = 30f * density
        val cx = width / 2f
        val cy = height / 2f
        val scaleX = (cx - margin) / abs(hit.dx).coerceAtLeast(0.001f)
        val scaleY = (cy - margin) / abs(hit.dy).coerceAtLeast(0.001f)
        val distance = minOf(scaleX, scaleY)
        val ex = (cx + hit.dx * distance).coerceIn(margin, width - margin)
        val ey = (cy + hit.dy * distance).coerceIn(margin, height - margin)

        val label = "${hit.label}  ${(hit.confidence * 100).toInt()}%"
        val padding = 9f * density
        val boxWidth = textPaint.measureText(label) + padding * 2 + 18f * density
        val boxHeight = 32f * density
        val left = (ex - boxWidth / 2).coerceIn(4f, width - boxWidth - 4f)
        val top = (ey - boxHeight / 2).coerceIn(4f, height - boxHeight - 4f)
        canvas.drawRoundRect(
            RectF(left, top, left + boxWidth, top + boxHeight),
            10f * density, 10f * density, badgePaint
        )

        val angle = atan2(hit.dy, hit.dx)
        val arrowLength = 8f * density
        val arrowX = left + padding + 7f * density
        val arrowY = ey.coerceIn(top + 10f * density, top + boxHeight - 10f * density)
        val path = Path().apply {
            moveTo(arrowX + cos(angle) * arrowLength, arrowY + sin(angle) * arrowLength)
            lineTo(
                arrowX + cos(angle + 2.5f) * arrowLength,
                arrowY + sin(angle + 2.5f) * arrowLength
            )
            lineTo(
                arrowX + cos(angle - 2.5f) * arrowLength,
                arrowY + sin(angle - 2.5f) * arrowLength
            )
            close()
        }
        canvas.drawPath(path, arrowPaint)
        canvas.drawText(label, left + padding + 16f * density, top + boxHeight * 0.66f, textPaint)
    }
}
