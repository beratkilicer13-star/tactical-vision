package com.tacticalvision.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

class LiveStatsOverlayView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 12, 25, 17)
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * resources.displayMetrics.scaledDensity
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
    }

    @Volatile private var sceneStatus: SceneVisibilityAnalyzer.SceneStatus? = null
    @Volatile private var performanceMetrics: LivePerformanceAnalyzer.Metrics? = null
    @Volatile private var motionStatus: ScreenMotionAnalyzer.MotionStatus? = null
    @Volatile private var enabled = true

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
            sceneStatus = null
            performanceMetrics = null
            motionStatus = null
        }
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!enabled) return

        val now = System.currentTimeMillis()
        val metrics = performanceMetrics
        if (metrics != null && now - metrics.timestampMs < 1800L) {
            drawPanel(canvas, "LIVE  ${metrics.fps.toInt()} FPS  •  ${metrics.processingMs} ms", 18f)
        }

        val scene = sceneStatus
        if (scene != null && now - scene.timestampMs < 1800L) {
            val label = "GÖRÜŞ: ${scene.label}"
            val padding = 10f * density
            val boxHeight = 32f * density
            val boxWidth = textPaint.measureText(label) + padding * 2
            val left = (width - boxWidth) / 2f
            val top = 18f * density
            canvas.drawRoundRect(RectF(left, top, left + boxWidth, top + boxHeight), 9f * density, 9f * density, panelPaint)
            canvas.drawText(label, left + padding, top + boxHeight * 0.66f, textPaint)
        }

        val motion = motionStatus
        if (motion != null && now - motion.timestampMs < 1800L) {
            drawPanel(canvas, "KAMERA  ${motion.label}  ${motion.score}%", 55f)
        }
    }

    private fun drawPanel(canvas: Canvas, label: String, topDp: Float) {
        val padding = 9f * density
        val boxHeight = 29f * density
        val boxWidth = textPaint.measureText(label) + padding * 2
        val left = 14f * density
        val top = topDp * density
        canvas.drawRoundRect(RectF(left, top, left + boxWidth, top + boxHeight), 8f * density, 8f * density, panelPaint)
        canvas.drawText(label, left + padding, top + boxHeight * 0.66f, textPaint)
    }
}
